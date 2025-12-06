package com.depchain.lib.consensus;

import com.depchain.lib.DataContainer;
import com.depchain.lib.crypto.CryptoLib;
import com.depchain.lib.util.Tuple;
import com.depchain.server.transactions.BatchInfo;
import com.depchain.server.transactions.Transaction;

import java.io.Serializable;
import java.security.PublicKey;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

public class ByzantineReadWriteEpochConsensus {

    public interface ConsensusDecidedListener {
        void onDecided(int consensusId, Serializable value);
    }

    public interface ConsensusAbortedListener {
        void onAborted(int consensusId);
    }

    private final ConsensusDataContainer container;

    private final ConsensusDecidedListener decidedListener;

    private final ConsensusAbortedListener abortedListener;

    private static final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);

    private static final int TIMEOUT = 45000;

    private final HashMap<Integer, ScheduledFuture<?>> abortTimers = new HashMap<>();

    public ByzantineReadWriteEpochConsensus(
            ConsensusNetwork network,
            ConsensusDecidedListener listener,
            ConsensusAbortedListener abortedListener
    ) {
        this.container = new ConsensusDataContainer(network);
        this.decidedListener = listener;
        this.abortedListener = abortedListener;
        network.setConsensusListener(new ConsensusNetwork.ConsensusListener() {
            public void onWrite(int nodeId, int consensusId, int timestamp, Value value) {
                onWriteDeliver(nodeId, consensusId, timestamp, value);
            }

            public void onAccept(int nodeId, int consensusId, int timestamp, Value value) {
                onAcceptDeliver(nodeId, consensusId, timestamp, value);
            }
        });
        SignedConditionalCollect cc = new SignedConditionalCollect(this.container, new SignedConditionalCollect.SignedCCListener() {
            @Override
            public void deliverValue(int consensusId, int timestamp, Tuple<Integer, Value> value) {
                onCCDeliver(consensusId, timestamp, value);
            }

            @Override
            public void onAborted(int consensusId, int timestamp) {
                abort(consensusId, timestamp);
            }
        });
    }

    /**
     * Propose a value to the set of nodes
     * @param value The value to propose
     * @param time The timestamp of the proposal
     * @param signature The signature of the value
     * @return The consensus id
     */
    public int propose(Serializable value, List<Integer> requesIds, List<String> signatures) {
        int consensusId = container.consensusId.incrementAndGet();
        int timestamp = container.epochTimestamp.get();
        ConsensusInstance consensusInstance = container.states.get(consensusId);
        if (consensusInstance == null) {
            // Create a new consensus instance
            consensusInstance = new ConsensusInstance(
                    new Tuple<>(timestamp, new Value(value, requesIds, signatures)),
                    new ArrayList<>(),
                    container.generalData.totalNodes
            );
            container.states.put(consensusId, consensusInstance);
        } else if(consensusInstance.state.receivedValue == null) {
            consensusInstance.state.receivedValue = new Tuple<>(timestamp, new Value(value, requesIds, signatures));
        }
        consensusInstance.collect = false;
        abortTimers.put(consensusId, scheduler.schedule(() -> abort(consensusId, timestamp), TIMEOUT, TimeUnit.MILLISECONDS));

        if(container.generalData.amILeader) {
            container.network.sendRead(consensusId, timestamp);
        }

        return consensusId;
    }

    private void onCCDeliver(int consensusId, int timestamp, Tuple<Integer, Value> value) {
        if (!container.checkTimestamp(timestamp))
            return;

        ConsensusInstance consensusInstance = container.states.get(consensusId);
        if (consensusInstance == null) {
            return;
        }

        // if(!consensusInstance.phase.equals("COLLECTED")) {
        //     System.out.println("[BCC] Error: consensus instance in wrong phase");
        //     return;
        // }

        consensusInstance.state.writeset.removeIf(write -> write.x == timestamp && write.y.equals(value.y));
        consensusInstance.state.writeset.add(new Tuple<>(value.x, value.y));
        consensusInstance.written.set(container.generalData.nodeId, value.y);

        if(container.generalData.behaviour.equals("FORGE_WRITE")) {
            consensusInstance.phase = "WRITE";
            BatchInfo info = ByzantineBehavior.fakeBatchInfo(3);
            container.network.sendWrite(consensusId, timestamp, new Value(info, Collections.nCopies(3, 0), Collections.nCopies(3, "FAKESIGNATURE")));
        } else {

            BatchInfo batchInfo = (BatchInfo) value.y.value;

            for(int i = 0; i < batchInfo.transactions.size(); i++) {
                Transaction transaction = batchInfo.transactions.get(i);
                Integer requestId = value.y.requestIds.get(i);
                String signature = value.y.signatures.get(i);
                PublicKey clientPublicKey = container.generalData.clientInfos.get(transaction.senderAddress).publicKey;

                try {
                    System.out.println("[BEP] Node" + container.generalData.nodeId + " verifying signature for transaction: " + transaction.data.toString() + requestId + "\n -> Signature: " + signature);
                    if(!CryptoLib.verifySignature(transaction.data.toString() + requestId, signature, clientPublicKey)) {
                        System.out.println("[BEP] Node" + container.generalData.nodeId + " received invalid signature in client proposed value\n"
                                            + " -> Transaction: " + (transaction.data.toString() + requestId) + "\n -> Signature: " + signature
                        );
                        abort(consensusId, timestamp);
                        return;
                    }
                } catch (Exception e) {
                    System.out.println(e.getMessage());
                    abort(consensusId, timestamp);
                    return;
                }
                
            }

            System.out.println("###################################\n[BEP] Node" + container.generalData.nodeId + " sending WRITE for consensus no. " + consensusId + " with value: " + value.y + "\n###################################");
            consensusInstance.phase = "WRITE";
            container.network.sendWrite(consensusId, timestamp, value.y);
        }
    }

    private void onWriteDeliver(int nodeId, int consensusId, int timestamp, Value value) {
        System.out.println("[BEP] Node" + container.generalData.nodeId + " received WRITE from " + nodeId + " for consensus no. " + consensusId + " with value: " + value);
        if (!container.checkTimestamp(timestamp))
            return;

        ConsensusInstance consensusInstance = container.states.get(consensusId);

        synchronized (this) {
            consensusInstance.written.set(nodeId, value);
            // if(!consensusInstance.phase.equals("WRITE")) {
            //     return;
            // }
            // Find if there is a value that has been written by a majority of nodes
            Value quorumWritten = null;
            int byzQuorum = (container.generalData.faultyNodes + container.generalData.totalNodes) / 2;

            // If we haven't received enough messages to reach majority, then return
            if (consensusInstance.getWrittenSize() < byzQuorum) {
                return;
            }

            Tuple<Value, Integer> freqWritten = consensusInstance.getMostFrequentWrittenValue();

            if (freqWritten.y == byzQuorum+1) {
                quorumWritten = freqWritten.x;
            } else if (freqWritten.y > byzQuorum+1) {
                return;
            }

            // If such value exists, send ACCEPT to all nodes
            if (quorumWritten != null) {
                consensusInstance.state.receivedValue = new Tuple<>(container.epochTimestamp.get(), quorumWritten);
                consensusInstance.written = new CopyOnWriteArrayList<>(Collections.nCopies(container.generalData.totalNodes, null));
                consensusInstance.accepted.set(container.generalData.nodeId, quorumWritten);
                System.out.println("[BEP] Node" + container.generalData.nodeId + " sending ACCEPT for consensus no. " + consensusId + " with value: " + quorumWritten);

                if(container.generalData.behaviour.equals("FORGE_ACCEPT")) {
                    BatchInfo info = ByzantineBehavior.fakeBatchInfo(3);
                    container.network.sendAccept(consensusId, timestamp, new Value(info, Collections.nCopies(3, 0), Collections.nCopies(3, "FAKESIGNATURE")));
                } else {
                    System.out.println("###################################\n[BEP] Node" + container.generalData.nodeId + " sending ACCEPT for consensus no. " + consensusId + " with value: " + quorumWritten + "\n###################################");
                    container.network.sendAccept(consensusId, timestamp, quorumWritten);
                }
                consensusInstance.phase = "ACCEPT";
                return;
            }

            // If we have already received all the messages and still no majority value, then abort
            if (consensusInstance.getWrittenSize() == container.generalData.totalNodes) {
                System.out.println("Node " + container.generalData.nodeId + " ABORTING consensus no. " + consensusId + " in WRITE PHASE");
                abort(consensusId, timestamp);
            }

        }

    }

    /**
     * This method is called when a node receives an ACCEPT message from another node
     * @param nodeId The node that sent the ACCEPT message
     * @param consensusId The consensus instance id
     * @param timestamp The timestamp of the epoch
     * @param value The value that the node is accepting
     */
    private void onAcceptDeliver(int nodeId, int consensusId, int timestamp, Value value) {
        // If the timestamp is not valid, then return
        if (!container.checkTimestamp(timestamp))
            return;

        ConsensusInstance consensusInstance = container.states.get(consensusId);

        synchronized (this) {

            System.out.println("[BEP] Node" + container.generalData.nodeId + " received ACCEPT from " + nodeId + " for consensus no. " + consensusId + " with value: " + value);
            consensusInstance.accepted.set(nodeId, value);
            // if(!consensusInstance.phase.equals("ACCEPT")) {
            //     System.out.println("[BEP] Node" + container.generalData.nodeId + " received ACCEPT in wrong phase");
            //     return;
            // }

            // Check if there is any value that has been accepted by a majority
            Value quorumAccepted = null;
            int byzQuorum = (container.generalData.faultyNodes + container.generalData.totalNodes) / 2;

            // If we haven't received enough messages to reach majority, then return
            if (consensusInstance.getAcceptedSize() < byzQuorum) {
                // System.out.println("[BEP] Node" + container.generalData.nodeId + " has not received enough ACCEPT messages for consensus no. " + consensusId + "\n ACCEPTED: " + consensusInstance.getAcceptedSize() + " MAJORITY: " + majority);
                return;
            }

            // Get the value with the most frequency among the accepted values
            Tuple<Value, Integer> freqAccepted = consensusInstance.getMostFrequentAcceptedValue();
            if (freqAccepted.y == byzQuorum+1) {
                quorumAccepted = freqAccepted.x;
            } else if (freqAccepted.y > byzQuorum+1) {
                return;
            }

            // If there is some value that has been accepted by a majority
            if (quorumAccepted != null) {
                // Decide the value
                System.out.println("[BEP] Node" + container.generalData.nodeId + " decided value: " + quorumAccepted);
                consensusInstance.accepted = new CopyOnWriteArrayList<>(Collections.nCopies(container.generalData.totalNodes, null));
                decide(consensusId, timestamp, quorumAccepted);
                return;
            }

            // If we have already received all the messages and still no majority value, then abort
            if (consensusInstance.getAcceptedSize() == container.generalData.totalNodes) {
                System.out.println("Node " + container.generalData.nodeId + " ABORTING consensus no. " + consensusId + " in ACCEPT PHASE");
                abort(consensusId, timestamp);
            }

        }

    }

    private void decide(int consensusId, int timestamp, Value value) {
        System.out.println("########## \n Decided value: " + value + "\n ##########");
        container.states.get(consensusId).phase = "DECIDED";
        abortTimers.get(consensusId).cancel(true);
        abortTimers.remove(consensusId);
        decidedListener.onDecided(consensusId, value.value);
    }

    private void abort(int consensusId, int timestamp) {
        ConsensusInstance consensusInstance = container.states.get(consensusId);
        consensusInstance.phase = "ABORT";
        System.out.println("########## \n COMPLAIN - Consensus number " + consensusId + "\n ##########");
        // Reset the written and accepted
        consensusInstance.written = new CopyOnWriteArrayList<>(Collections.nCopies(container.generalData.totalNodes, null));
        consensusInstance.accepted = new CopyOnWriteArrayList<>(Collections.nCopies(container.generalData.totalNodes, null));
        if(abortTimers.get(consensusId) != null) {
            abortTimers.get(consensusId).cancel(true);
            abortTimers.remove(consensusId);
        }
        abortedListener.onAborted(consensusId);
    }

    public interface ConsensusState extends Serializable {
    }

    public static final class State implements ConsensusState {

        public Tuple<Integer, Value> receivedValue;
        public List<Tuple<Integer, Serializable>> writeset;

        public State(
                Tuple<Integer, Value> receivedValue,
                List<Tuple<Integer, Serializable>> writeset,
                int totalNodes
        ) {
            this.receivedValue = receivedValue;
            this.writeset = new CopyOnWriteArrayList<>(writeset);
        }

        public State(int totalNodes) {
            this.receivedValue = null;
            this.writeset = new CopyOnWriteArrayList<>();
        }

        @Override
        public String toString() {
            return "State{" + receivedValue + ", " + writeset + "}";
        }

    }

    public static class Value implements Serializable {
        public Serializable value;
        public final List<Integer> requestIds;
        public final List<String> signatures;

        public Value(Serializable value, List<Integer> requestIds, List<String> signatures) {
            this.value = value;
            this.requestIds = requestIds;
            this.signatures = signatures;
        }

        @Override
        public boolean equals(Object o) {

            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            Value v = (Value) o;
            return v.value.equals(value);
        }

        @Override
        public int hashCode() {
            return Objects.hash(value);
        }

        @Override
        public String toString() {
            return "Value{" + value.toString() + "}";
        }
    }

    public static final class EmptyState implements ConsensusState {}

    /**
     * This class represents the state of an instance of the consensus
     */
    public static final class ConsensusInstance {

        public State state;

        // Value to write per node
        public List<Value> written;

        // Accepted value per node
        public List<Value> accepted;

        public boolean collect = false;

        public String phase = "READ";

        public ConsensusInstance(
                Tuple<Integer, Value> receivedValue,
                List<Tuple<Integer, Serializable>> writeset,
                int totalNodes
        ) {
            state = new State(receivedValue, writeset, totalNodes);
            this.written = new CopyOnWriteArrayList<>(Collections.nCopies(totalNodes, null));
            this.accepted = new CopyOnWriteArrayList<>(Collections.nCopies(totalNodes, null));
        }

        public ConsensusInstance(int totalNodes) {
            state = new State(totalNodes);
            this.written = new CopyOnWriteArrayList<>(Collections.nCopies(totalNodes, null));
            this.accepted = new CopyOnWriteArrayList<>(Collections.nCopies(totalNodes, null));
        }

        public int getWrittenSize() {
            // count non null values
            return (int) written.stream().filter(Objects::nonNull).count();
        }

        public int getAcceptedSize() {
            // count non null values
            return (int) accepted.stream().filter(Objects::nonNull).count();
        }

        public Tuple<Value, Integer> getMostFrequentWrittenValue() {
            return findMostFrequent(written);
        }

        public Tuple<Value, Integer> getMostFrequentAcceptedValue() {
            return findMostFrequent(accepted);
        }

        private Tuple<Value, Integer> findMostFrequent(List<Value> list) {
            Map<Value, Integer> frequencyMap = new HashMap<>();
            for(Value value : list) {
                frequencyMap.put(value, frequencyMap.getOrDefault(value, 0) + 1);
            }
            // Find the element with the highest frequency
            Map.Entry<Value, Integer> mostFrequent = frequencyMap.entrySet()
                    .stream()
                    .max(Map.Entry.comparingByValue())
                    .orElseThrow();
            return new Tuple<>(mostFrequent.getKey(), mostFrequent.getValue());
        }
    }
}