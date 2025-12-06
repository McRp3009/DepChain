package com.depchain.server.blockchain;

import com.depchain.lib.DataContainer;
import com.depchain.lib.consensus.ByzantineReadWriteEpochConsensus;
import com.depchain.lib.consensus.ConsensusNetwork;
import com.depchain.server.ClientHandler;
import com.depchain.server.ClientHandler.NodeListener;
import com.depchain.server.transactions.BatchInfo;
import com.depchain.server.transactions.Transaction;
import com.depchain.server.transactions.TransactionHandler;

import java.io.File;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

import org.json.JSONObject;

// DUVIDA EXISTENCIAL - N DEVIAMOS PERSISTIR O DATACONTAINER?
// - os contadores dos clientes precisam ser persistidos
// - os contadores dos consensos precisam ser persistidos
// - os contadores dos blocos precisam ser persistidos
// ESCLARECER COM O WANG

public class BlockchainNode {

    private final DataContainer dataContainer;
    private final BlockChain chain;
    private final ByzantineReadWriteEpochConsensus consensus;
    private ClientHandler clientHandler;
    private TransactionHandler transactionHandler;

    private final AtomicInteger finishedConsensus = new AtomicInteger(0);
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition condition = lock.newCondition();

    public BlockchainNode(DataContainer dataContainer, ConsensusNetwork network) {
        this.dataContainer = dataContainer;
        String dir = "node_" + dataContainer.nodeId + File.separator;
        this.chain = new BlockChain(dir);
        if(chain.getSize() == 0) {
            this.chain.createBlock(List.of());
        }
        this.consensus = new ByzantineReadWriteEpochConsensus(
                network,
                this::onDecided,
                this::onAborted
        );
        int nodeId = dataContainer.nodeId;
        int port = dataContainer.socketAddresses.get(nodeId).y;
        try {
            clientHandler = new ClientHandler(
                port,
                this::onBatching
            );
            transactionHandler = new TransactionHandler();
        } catch (Exception e) {
            System.out.println("Client connection failed");
            e.printStackTrace();
            System.out.println(e.getMessage());
        }
    
    }

    public int onBatching(List<Transaction> transactions, List<Integer> requestIds, List<String> signatures) { 
        BatchInfo batchInfo = new BatchInfo();
        batchInfo.transactions = transactions;
        return consensus.propose(batchInfo, requestIds, signatures);
    }

    /**
     * Initiate the process of proposing a new block to the blockchain
     * @param data Data to be appended
     * @param timestamp Timestamp of the data
     * @param signature Signature of the data
     * @return Consensus ID associated to the proposal
     */
    // public int onAppend(String data, Instant timestamp, String signature) {
    //     return consensus.propose(data, timestamp, signature);
    // }

    /**
     * This method is called when a consensus decided some value
     * @param consensusId Consensus ID
     * @param value Value decided by the consensus
     */
    private void onDecided(int consensusId, Object value) {

        lock.lock();
        try {

            BatchInfo batchInfo = (BatchInfo) value;
            
            while(consensusId != (finishedConsensus.get() + 1)) {
                condition.await();
            }


            finishedConsensus.incrementAndGet();

            // BLOCK_START
            // timestamp=2025-03-25T12:00:00Z
            // previous_hash=0xabc123
            // block_hash=0xdef456
            // transactions=2
            // tx_1=0x123456789abcdef -> 0x987654321abcdef : 5000
            // tx_2=0x987654321abcdef -> 0x123456789abcdef : 3000
            // BLOCK_END

            // é a vez de lidar com o consenso consensusId
            // criar bloco -> correr transacoes
            List<String> results = transactionHandler.runTransactions(batchInfo);

            int index = chain.createBlock(batchInfo.transactions);

            clientHandler.notifyClients(consensusId, index, results);
            //     -> write to disk
            // notify client

            condition.signalAll();     
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            e.printStackTrace();
        } finally {
            lock.unlock();
        }

        System.out.println("Node " + dataContainer.nodeId + " finished processing consensus " + consensusId);

    }

    private void onAborted(int consensusId) {
        clientHandler.onRequestAborted(consensusId);
    }

    public void viewBlockchain() {
        System.out.println("Node " + dataContainer.nodeId + " has the following blockchain:");
        for(Block block : chain.getChain()) {
            System.out.println("-> " + block);
        }
    }

}