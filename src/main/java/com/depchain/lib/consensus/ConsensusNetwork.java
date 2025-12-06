package com.depchain.lib.consensus;

import com.depchain.lib.DataContainer;
import com.depchain.lib.network.AuthenticatedPerfectLink;
import com.depchain.lib.util.Tuple;

import java.io.Serializable;
import java.net.InetAddress;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * This class works as mediator between the consensus
 * events and the network. It is responsible for creating
 * messages and sending them to the network and invoke the
 * correct events when a message is received. Basically
 * it's a home-brewed RPC.
 */
public class ConsensusNetwork {

    public interface ConsensusListener {
        /**
         * Function to handle the WRITE message
         * @param nodeId The ID of the node that sent the message
         * @param consensusId The ID of the consensus instance
         * @param timestamp The timestamp of the consensus instance
         * @param value The value to be written
         */
        void onWrite(int nodeId, int consensusId, int timestamp, ByzantineReadWriteEpochConsensus.Value value);

        void onAccept(int nodeId, int consensusId, int timestamp, ByzantineReadWriteEpochConsensus.Value value);
    }

    public interface CondCollectListener {
        /**
         * Function to handle the READ operation
         * @param consensusId The ID of the consensus instance
         * @param timestamp The timestamp of the consensus instance
         */
        void onRead(int nodeId, int consensusId, int timestamp);

        /**
         * Function to handle the INPUT operation
         * (or a.k.a. SEND operation)
         * @param consensusId The ID of the consensus instance
         *                    that is sending the state
         * @param timestamp The timestamp of the consensus instance
         * @param signedState The signed state received
         */
        void onInput(int nodeId, int consensusId, int timestamp, Tuple<Serializable, String> signedState);

        /**
         * Function to handle the COLLECTED operation
         * @param consensusId The ID of the consensus instance
         * @param timestamp The timestamp of the consensus instance
         * @param states The list of states collected
         */
        void onCollected(int nodeId, int consensusId, int timestamp, Map<Integer, Tuple<Serializable, String>> states);
    }

    private final DataContainer dataContainer;
    private final List<AuthenticatedPerfectLink> links;
    private ConsensusListener consensusListener;
    private CondCollectListener condCollectListener;

    public ConsensusNetwork(
            DataContainer container,
            List<AuthenticatedPerfectLink> links
    ) {
        this.dataContainer = container;
        this.links = links;
    }

    public void setConsensusListener(ConsensusListener consensusListener) {
        this.consensusListener = consensusListener;
    }

    public void setCondCollectListener(CondCollectListener condCollectListener) {
        this.condCollectListener = condCollectListener;
    }

    public void addLink(AuthenticatedPerfectLink link) {
        links.add(link);
    }

    public int linkSize() {
        return links.size();
    }

    /**
     * This function is called by the consensus to invoke
     * the Input method
     * @param consensusId The ID of the consensus instance
     */
    public void sendRead(int consensusId, int timestamp) {
        ReadMessage readMessage = new ReadMessage(consensusId, timestamp);
        for (int i = 0; i < links.size(); i++) {

            if(i == dataContainer.nodeId) {
                condCollectListener.onRead(i, readMessage.consensusId, readMessage.timestamp);
                continue;
            }

            AuthenticatedPerfectLink link = links.get(i);
            try {
                
                link.send(readMessage);
                //Thread.sleep(250);
            } catch (Exception e) {
                System.err.println("Error sending message to node");
                System.out.println(e.getMessage());
            }
        }
    }

    /**
     * This function is called by the consensus to invoke
     * the Write method
     * @param consensusId The ID of the consensus instance
     * @param value The value to be written
     */
    public void sendWrite(int consensusId, int timestamp, Serializable value) {

        if(dataContainer.behaviour.equals("STOP_RESPONSE")) {
            return;
        }

        WriteMessage<Serializable> msg = new WriteMessage<>(consensusId, timestamp, value);
        for (int i = 0; i < links.size(); i++) {
            if(i == dataContainer.nodeId) continue;
            AuthenticatedPerfectLink link = links.get(i);
            try {
                link.send(msg);
                //Thread.sleep(250);
            } catch (Exception e) {
                System.err.println("Error sending message to node");
                System.out.println(e.getMessage());
            }
        }
    }

    public void sendAccept(int consensusId, int timestamp, Serializable value) {
        if(dataContainer.behaviour.equals("STOP_RESPONSE")) {
            return;
        }
        AcceptMessage<Serializable> msg = new AcceptMessage<>(consensusId, timestamp, value);
        for (int i = 0; i < links.size(); i++) {
            if(i == dataContainer.nodeId) continue;
            AuthenticatedPerfectLink link = links.get(i);
            try {
                link.send(msg);
                //Thread.sleep(250);
            } catch (Exception e) {
                System.err.println("Error sending message to node");
                System.out.println(e.getMessage());
            }
        }
    }

    /**
     * This function is called by the conditional collect to
     * send the state to the leader
     * @param consensusId The ID of the consensus instance
     * @param signedState The signed state to be sent
     */
    public void sendInput(int consensusId, int timestamp, Tuple<Serializable, String> signedState) {
        if(dataContainer.behaviour.equals("STOP_RESPONSE")) {
            return;
        }

        AuthenticatedPerfectLink leaderLink = links.get(dataContainer.leaderId);
        try {
            leaderLink.send(new InputMessage<>(consensusId, timestamp, signedState));
            //Thread.sleep(250);
        } catch (Exception e) {
            System.err.println("Error sending message to node");
            System.out.println(e.getMessage());
        }
    }

    /**
     * This function is called by the leader conditional collect to send the
     * collected states to all the nodes
     * @param consensusId The ID of the consensus instance
     * @param states The list of states to be sent
     */
    public <T extends Serializable> void sendCollected(int consensusId, int timestamp, Map<Integer, Tuple<T, String>> states) {

        if(dataContainer.behaviour.equals("STOP_RESPONSE")) {
            return;
        }

        if(dataContainer.behaviour.equals("FAKE_STATES")) {
            Tuple<Serializable, String> fakeState = ByzantineBehavior.createFakeState(dataContainer.privateKey, dataContainer.totalNodes);
            HashMap<Integer, Tuple<T, String>> fake_states = new HashMap<>();
            int victim = (dataContainer.nodeId + 1) % dataContainer.totalNodes;
            for(Map.Entry<Integer, Tuple<T, String>> entry : states.entrySet()) {
                if(entry.getKey() == victim) {
                    fake_states.put(dataContainer.leaderId, (Tuple<T, String>) fakeState);
                }
                fake_states.put(entry.getKey(), entry.getValue());
            }
            for (int i = 0; i < links.size(); i++) {
                AuthenticatedPerfectLink link = links.get(i);
                try {
                    if(victim == i) {
                        link.send(new CollectedMessage<>(consensusId, timestamp, fake_states));
                    } else {

                        if(i == dataContainer.nodeId) {

                            HashMap<Integer, Tuple<Serializable, String>> states2 = new HashMap<>();
                            for(Map.Entry<Integer, Tuple<T, String>> entry : states.entrySet()) {
                                states2.put(entry.getKey(), (Tuple<Serializable, String>) entry.getValue());
                            }
                            condCollectListener.onCollected(i, consensusId, timestamp, states2);
                            continue;
                        }

                        link.send(new CollectedMessage<>(consensusId, timestamp, states));
                    }
                    //Thread.sleep(250);
                } catch (Exception e) {
                    System.err.println("Error sending message to node");
                    System.out.println(e.getMessage());
                }
            }

        } else {
            for(int i = 0; i < links.size(); i++) {
                AuthenticatedPerfectLink link = links.get(i);
                try {
                    if(i == dataContainer.nodeId) {

                        HashMap<Integer, Tuple<Serializable, String>> states2 = new HashMap<>();
                        for(Map.Entry<Integer, Tuple<T, String>> entry : states.entrySet()) {
                            states2.put(entry.getKey(), (Tuple<Serializable, String>) entry.getValue());
                        }
                        condCollectListener.onCollected(i, consensusId, timestamp, states2);
                        continue;
                    }

                    link.send(new CollectedMessage<>(consensusId, timestamp, states));
                    //Thread.sleep(250);
                } catch (Exception e) {
                    System.err.println("Error sending message to node");
                    System.out.println(e.getMessage());
                }
            }
        }
    }

    public void onReceive(int channelId, Object message, InetAddress address, int port) {

        // System.out.println("[APL] Received AuthedMessage message = " + message.getClass().getSimpleName() + " " + address + " port: " + port);

        if(dataContainer.behaviour.equals("STOP_RESPONSE")) {
            return;
        }

        if (message instanceof ReadMessage readMessage) {
            condCollectListener.onRead(channelId, readMessage.consensusId, readMessage.timestamp);
        } else if (message instanceof InputMessage inputMessage) {
            // System.out.println("calling input");
            condCollectListener.onInput(channelId, inputMessage.consensusId, inputMessage.timestamp, inputMessage.signedState);
        } else if (message instanceof CollectedMessage collectedMessage) {
            condCollectListener.onCollected(channelId, collectedMessage.consensusId, collectedMessage.timestamp, collectedMessage.states);
        } else if (message instanceof WriteMessage writeMessage) {
            consensusListener.onWrite(channelId, writeMessage.consensusId, writeMessage.timestamp, (ByzantineReadWriteEpochConsensus.Value) writeMessage.value);
        } else if (message instanceof AcceptMessage acceptMessage) {
            consensusListener.onAccept(channelId, acceptMessage.consensusId, acceptMessage.timestamp, (ByzantineReadWriteEpochConsensus.Value) acceptMessage.value);
        }
    }

    public void stop() {
        for (AuthenticatedPerfectLink link : links) {
            link.stop();
        }
    }


    private record ReadMessage(int consensusId, int timestamp) implements Serializable {}

    private record InputMessage<T extends Serializable>(int consensusId, int timestamp, Tuple<T, String> signedState) implements Serializable {
        public InputMessage {
            Objects.requireNonNull(signedState);
        }
    }

    private record CollectedMessage<T extends Serializable>(int consensusId, int timestamp, Map<Integer, Tuple<T, String>> states) implements Serializable {
        public CollectedMessage {
            Objects.requireNonNull(states);
        }
    }

    private record WriteMessage<T extends Serializable>(int consensusId, int timestamp, T value) implements Serializable {
        public WriteMessage {
            Objects.requireNonNull(value);
        }
    }

    private record AcceptMessage<T extends Serializable>(int consensusId, int timestamp, T value) implements Serializable {
        public AcceptMessage {
            Objects.requireNonNull(value);
        }
    }

    @Override
    public String toString() {
        return "ConsensusNetwork{" +
                "dataContainer=" + dataContainer +
                ", links=" + links +
                '}';
    }
}
