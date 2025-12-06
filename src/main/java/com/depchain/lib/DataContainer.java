package com.depchain.lib;

import com.depchain.lib.util.Tuple;
import com.depchain.server.ContractInfo;

import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.List;
import java.util.Map;

/**
 * This class saves the information of each node
 */
public class DataContainer {

    private static DataContainer instance;

    private DataContainer() {
    }

    public static DataContainer getInstance() {
        if (instance == null) {
            instance = new DataContainer();
        }
        return instance;
    }

    // Current node id
    public int nodeId;

    // Leader node id
    public int leaderId;

    public boolean amILeader;

    public int totalNodes;

    public int faultyNodes;

    // Addresses of all nodes, <address, port>
    public List<Tuple<String, Integer>> socketAddresses;

    // Public keys of all nodes
    public List<PublicKey> publicKeys;

    // Private key of the current node
    public PrivateKey privateKey;

    public String behaviour;
    
    public Map<String, ClientInfo> clientInfos;

    public Map<String, ContractInfo> contractInfos;

    @Override
    public String toString() {
        return "DataContainer{" +
                "nodeId=" + nodeId +
                ", leaderId=" + leaderId +
                ", amILeader=" + amILeader +
                ", totalNodes=" + totalNodes +
                ", faultyNodes=" + faultyNodes +
                ", behaviour='" + behaviour + '\'' +
                '}';
    }
}
