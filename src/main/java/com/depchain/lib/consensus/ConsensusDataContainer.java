package com.depchain.lib.consensus;
import com.depchain.lib.DataContainer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public class ConsensusDataContainer {

    public DataContainer generalData;

    public Map<Integer, ByzantineReadWriteEpochConsensus.ConsensusInstance> states = new ConcurrentHashMap<>();

    public AtomicInteger consensusId = new AtomicInteger(0);

    public AtomicInteger epochTimestamp = new AtomicInteger(0);

    public ConsensusNetwork network;

    public ConsensusDataContainer(ConsensusNetwork network) {
        this.generalData = DataContainer.getInstance();
        this.network = network;
    }

    /**
     * Check the validity of the timestamp contained in the message.
     * If the given timestamp is higher than the current epoch timestamp,
     * update the epoch timestamp.
     * @param timestamp The timestamp to be checked
     * @return True if the timestamp is valid, i.e. equal or higher than
     *      the current one, false otherwise
     */
    public synchronized boolean checkTimestamp(int timestamp) {
        int currentTimestamp = this.epochTimestamp.get();
        if (timestamp == currentTimestamp) {
            return true;
        } else if (timestamp > currentTimestamp) {
            this.epochTimestamp.set(timestamp);
            return true;
        }
        return false;
    }
}
