package com.depchain.lib.consensus;

import com.depchain.lib.DataContainer;
import com.depchain.lib.consensus.ByzantineReadWriteEpochConsensus.*;
import com.depchain.lib.crypto.CryptoLib;
import com.depchain.lib.util.Tuple;
import com.depchain.server.transactions.BatchInfo;

import java.io.Serializable;
import java.security.PublicKey;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * This class performs a signed conditional collect operation.
 */
public class SignedConditionalCollect {

    public interface SignedCCListener {
        /**
         * This method delivers the safe value that can be
         * written in the consensus instance.
         * A safe value is a value that has been received
         * from a majority of nodes, or it's the value that
         * has been proposed by the leader.
         * @param consensusId The consensus instance id
         * @param timestamp The timestamp of the consensus instance
         * @param value The value that can be written in the consensus instance
         */
        void deliverValue(int consensusId, int timestamp, Tuple<Integer, Value> value);

        /**
         * To signalize the consensus instance has been aborted
         * @param consensusId The consensus instance id
         * @param timestamp The timestamp of the consensus instance
         */
        void onAborted(int consensusId, int timestamp);
    }

    private final ConsensusDataContainer container;

    private final SignedCCListener listener;

    private final Predicate predicate;

    // <consensus id, <timestamp, <state, signature>>>
    private final Map<Integer, Map<Integer, Map<Integer, Tuple<ConsensusState, String>>>> collectedStates = new ConcurrentHashMap<Integer, Map<Integer, Map<Integer, Tuple<ConsensusState, String>>>>();

    public SignedConditionalCollect(ConsensusDataContainer dataContainer, SignedCCListener listener) {
        this.container = dataContainer;
        this.listener = listener;
        this.predicate = new Predicate(dataContainer.generalData);
        this.container.network.setCondCollectListener(new ConsensusNetwork.CondCollectListener() {
            public void onRead(int nodeId, int consensusId, int timestamp) {
                read(nodeId, consensusId, timestamp);
            }

            public void onInput(int nodeId, int consensusId, int timestamp, Tuple<Serializable, String> signedState) {
                input(nodeId, consensusId, timestamp, signedState);
            }

            public void onCollected(int nodeId, int consensusId, int timestamp, Map<Integer, Tuple<Serializable, String>> states) {
                collected(nodeId, consensusId, timestamp, states);
            }
        });
    }

    public void read(int nodeId, int consensusId, int timestamp) {
        if (nodeId != container.generalData.leaderId) {
            return;
        }
        if (!container.checkTimestamp(timestamp))
            return;

        ConsensusInstance consensusInstance = container.states.get(consensusId);

        State state = consensusInstance.state;
        if(container.generalData.behaviour.equals("FAKE_STATE")) {
            BatchInfo info = ByzantineBehavior.fakeBatchInfo(3);
            state = new State(
                new Tuple<>(0, new Value(info, Collections.nCopies(3, 0), Collections.nCopies(3, "FAKESIGNATURE"))),
                new ArrayList<>(),
                container.generalData.totalNodes
            );
        }

        String signature;
        try {
            signature = CryptoLib.signMessage(state.toString() + consensusId, container.generalData.privateKey);
            System.out.println(" >>> Signed state with signature: " + state.toString());
            System.out.println(" >>> consensusId: " + consensusId);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        consensusInstance.phase = "COLLECTED";
        container.network.sendInput(consensusId, timestamp, new Tuple<>(state, signature));
    }

    public void input(int nodeId, int consensusId, int timestamp, Tuple<Serializable, String> signedState) {
        System.out.println(" -> Received input from node " + nodeId);
        Objects.requireNonNull(signedState);
        if (!container.checkTimestamp(timestamp)) {
            System.out.println("Error: invalid timestamp");
            return;
        }

        // Verify signature of the state
        ConsensusState state = (ConsensusState) signedState.x;
        String signature = signedState.y;
        PublicKey nodePubKey = container.generalData.publicKeys.get(nodeId);
        try {
            if (!CryptoLib.verifySignature(state.toString() + consensusId, signature, nodePubKey)) {
                System.out.println("Error: invalid signature from node " + nodeId);
                return;
            }
        } catch (Exception e) {
            System.out.println("Exception: invalid signature from node " + nodeId);
            throw new RuntimeException(e);
        }

        // Add the state to the list of collected states
        Map<Integer, Map<Integer, Tuple<ConsensusState, String>>> timestampStates = collectedStates.computeIfAbsent(consensusId, k -> new HashMap<>());
        Map<Integer, Tuple<ConsensusState, String>> states = timestampStates.computeIfAbsent(timestamp, k -> new ConcurrentHashMap<>());

        try {
            states.put(nodeId, new Tuple<>(state, signature));
        } catch (Exception e) {
            System.out.println(e.getMessage());
            throw new RuntimeException(e);
        }

        synchronized (this) {
            // Check if the state is ready to be collected, i.e., if it has been received from more than N - f nodes
            System.out.println(" -> Collected state from " + states.size() + " nodes");
            if (states.size() >= container.generalData.totalNodes - container.generalData.faultyNodes && !container.states.get(consensusId).collect) {
                container.states.get(consensusId).collect = true;
                container.network.sendCollected(consensusId, timestamp, states);
                System.out.println(" -> Collected state from " + states.size() + " nodes");
            }
        }
    }

    public <T extends Serializable> void collected(int nodeId, int consensusId, int timestamp, Map<Integer, Tuple<T, String>> states) {
        System.out.println(" -> Received collected from node " + nodeId);
        System.out.println(" -> after null" + states);
        Objects.requireNonNull(states);
        // Ignore if received not from the leader
        if (nodeId != container.generalData.leaderId) {
            return;
        }

        if (!container.checkTimestamp(timestamp)) {
            return;
        }

        if(states.size() < container.generalData.totalNodes - container.generalData.faultyNodes) {
            System.out.println(" -> Error: not enough states collected");
            listener.onAborted(consensusId, timestamp);
            return;
        }

        List<Tuple<ConsensusState, String>> collectedS = new ArrayList<>();

        // Iterate over all the states and verify signatures
        for(Map.Entry<Integer, Tuple<T, String>> entry : states.entrySet()) {
            int id = entry.getKey();
            Tuple<T, String> t = entry.getValue();
            PublicKey nodePubKey = container.generalData.publicKeys.get(id);
            ConsensusState state = (ConsensusState) t.x;
            String signature = t.y;
            try {
                if (!CryptoLib.verifySignature(state.toString() + consensusId, signature, nodePubKey)) {
                    System.out.println(" -> Error: invalid signature from node " + id + "\n Received = " + signature + "\n Signature = " + (state.toString() + consensusId));
                    listener.onAborted(consensusId, timestamp);
                    return;
                }
            } catch (Exception e) {
                e.printStackTrace();
                throw new RuntimeException(e);
            }
            collectedS.add(new Tuple<>(state, signature));
        }

        // Get the values with the highest timestamp
        List<State> quorumHighest = predicate.quorumHighest(collectedS);
        boolean isCertified = false;
        State certifiedValue = null;
        // Certify the value outputted by quorumHighest with the states
        for (State state : quorumHighest) {
            isCertified = predicate.certifiedValue(collectedS, state);
            if (isCertified) {
                certifiedValue = state;
                break;
            }
        }

        // If there is a certified value
        if (isCertified) {
            // Deliver the value to the consensus to proceed to the write phase
            System.out.println(" -> 1");
            listener.deliverValue(consensusId, timestamp, certifiedValue.receivedValue);
            return;
        }

        // Otherwise, check if the set of states is unbounded
        if (!predicate.isUnbounded(collectedS)) {
            System.out.println(" -> Error: unbounded set of states");
            // If it's not unbounded, abort the consensus, because
            // the leader is malicious
            listener.onAborted(consensusId, timestamp);
            return;
        }

        // If it's unbounded, deliver leader's value
        Tuple<ConsensusState, String> leaderState = collectedS.get(container.generalData.leaderId);
        if (leaderState.x instanceof EmptyState) {
            System.out.println(" -> 2");
            listener.deliverValue(consensusId, timestamp, null);
        } else {
            System.out.println(" -> 3");
            State leaderStateCasted = (State) leaderState.x;
            listener.deliverValue(consensusId, timestamp, leaderStateCasted.receivedValue);
        }

    }

    private record Predicate(DataContainer dataContainer) {

        /**
         * Get the states with the most recent received value among the
         * received states, i.e., the highest timestamp.
         *
         * @param states    List of received states
         * @return          The states with the most recent received value or
         *                  empty list if no state has a received value
         */
        public List<State> quorumHighest(List<Tuple<ConsensusState, String>> states) {
            Objects.requireNonNull(states);
            List<State> highest = new ArrayList<>();
            // Iterate over all states and find the highest one
            for (Tuple<ConsensusState, String> state : states) {
                ConsensusState s = state.x;
                // If the state is empty, ignore it
                if (s instanceof EmptyState)
                    continue;
                State someState = (State) s;
                if (someState.receivedValue == null)
                    continue;

                // If the list is empty, add the first state
                if (highest.isEmpty()) {
                    highest.add(someState);
                    continue;
                }

                // If the state has a higher timestamp, clear the list and add the state
                if (someState.receivedValue.x > highest.getFirst().receivedValue.x) {
                    highest.clear();
                    highest.add(someState);
                } else if (Objects.equals(someState.receivedValue.x, highest.getFirst().receivedValue.x)) {
                    // If the state has the same timestamp, add it to the list
                    highest.add(someState);
                }
            }
            return highest;
        }

        /**
         * Certify the value outputted by quorumHighest with the states, the value
         * is certified if it appears in more than f + 1 processes
         *
         * @param states        List of received states
         * @param quorumHighest The state with the most recent received value
         * @return True if the value is certified in the states, otherwise false
         */
        public boolean certifiedValue(List<Tuple<ConsensusState, String>> states, State quorumHighest) {
            if (quorumHighest == null)
                return false;
            Objects.requireNonNull(states);
            int counter = 0;
            Tuple<Integer, Value> v = quorumHighest.receivedValue;
            Serializable value = v.y.value;
            // Iterate over all states
            for (Tuple<ConsensusState, String> state : states) {
                ConsensusState s = state.x;
                if (s instanceof EmptyState)
                    continue;
                State someState = (State) s;
                // Iterate over all writes in the write set
                for (Tuple<Integer, Serializable> write : someState.writeset) {
                    if (value.equals(write)) {
                        counter++;
                    }
                }
            }
            // The value appears in more than f + 1 processes
            return counter >= dataContainer.faultyNodes + 1;
        }

        /**
         * Check if the set of states is unbounded, i.e., if there are more than N-f states
         * (inclusive) with timestamp 0 in their received value.
         * @param states    List of received states
         * @return          True if the set of states is unbounded, otherwise false
         */
        public boolean isUnbounded(List<Tuple<ConsensusState, String>> states) {
            Objects.requireNonNull(states);
            int counter = 0;
            // Iterate over all states
            for (Tuple<ConsensusState, String> state : states) {
                ConsensusState s = state.x;
                if (s instanceof EmptyState)
                    continue;
                State someState = (State) s;
                if (someState.receivedValue == null)
                    continue;
                if (someState.receivedValue.x == 0)
                    counter++;
            }
            // The value appears in at least N-f processes
            return counter >= (dataContainer.totalNodes - dataContainer.faultyNodes);
        }
    }
}
