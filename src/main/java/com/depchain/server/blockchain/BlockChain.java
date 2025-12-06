package com.depchain.server.blockchain;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;

import com.depchain.server.transactions.Transaction;

public class BlockChain {

    private final String nodeDir;

    private final List<Block> chain;

    public BlockChain(String dir) {
        this.nodeDir = dir;
        this.chain = new LinkedList<>();

        // TODO - LOAD BLOCKS

        File directory = new File(dir + "blocks");

        if(!directory.exists()) {
           return;
        }

        // fetch all files from that dir ordered by name - dir + BLOCK_PATH + index + ".json";
        File[] files = directory.listFiles();

        for (int i = 0; i < files.length; i++) {
            File file = files[i];
            String content = null;
            try {
                content = new String(Files.readAllBytes(Paths.get(file.getPath())));
                JSONObject blockObject = new JSONObject(content);
                Block block = new Block(blockObject, i);
                this.chain.add(block);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }
        
        
    }

    /**
     * Add a new block to the blockchain
     * @param timestamp Timestamp of the block
     * @param block Block data
     * @return Index of the added block in the blockchain
     */
    public synchronized int createBlock(List<Transaction> transactions) {
        int index = this.chain.size();
        String previousHash = this.chain.isEmpty() ? "null" : this.chain.get(this.chain.size() - 1).getHash();
        Block block = new Block(transactions, previousHash, index);
        block.saveBlockToDisk(nodeDir);
        this.chain.add(block);
        return index;
    }

    public String getLastHash() {
        return this.chain.get(this.chain.size() - 1).getHash();
    }

    public int getSize() {
        return this.chain.size();
    }

    public List<Block> getChain() {
        return chain;
    }
}