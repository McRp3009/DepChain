package com.depchain.server.blockchain;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;

import com.depchain.server.transactions.Transaction;

public class Block {

    private final String BLOCK_PATH = "blocks" + File.separator + "block_";

    private final Integer index;
    private final String hash;
    private final String previousHash;
    private final List<Transaction> transactions;
    private final Instant timestamp;

    public Block(List<Transaction> transactions, String previousHash, int index) {
        this.index = index;
        this.transactions = transactions;
        this.previousHash = previousHash;
        this.timestamp = Instant.now();
        this.hash = hashTransactions(); // Save the block to disk when created
    }

    public Block(JSONObject blockObject, int index) {
        JSONArray transactionsArray = blockObject.getJSONArray("transactions");
        List<Transaction> transactions = new LinkedList<>();
        for (int i = 0; i < transactionsArray.length(); i++) {
            JSONObject transactionObject = transactionsArray.getJSONObject(i);
            Transaction transaction = new Transaction(transactionObject);
            transactions.add(transaction);
        }
        this.index = index;
        this.hash = blockObject.getString("hash");
        this.previousHash = blockObject.getString("previousHash");
        this.transactions = transactions;
        this.timestamp = Instant.parse(blockObject.getString("timestamp"));
    }

    public void saveBlockToDisk(String dir) {
        JSONObject blockData = toJsonObject();
        String blockPath = dir + BLOCK_PATH + index + ".json";
        File file = new File(blockPath);

        // Ensure the parent directories exist
        file.getParentFile().mkdirs();

        try (FileWriter fileWriter = new FileWriter(file)) {
            fileWriter.write(blockData.toString(4)); // Pretty print with 4 spaces indentation
            fileWriter.flush();
        } catch (IOException e) {
            throw new RuntimeException("Error writing JSON to file: " + blockPath, e);
        }
    }

    public JSONObject toJsonObject() {
        JSONObject jsonObject = new JSONObject();
        jsonObject.put("hash", hash);
        jsonObject.put("previousHash", previousHash);
        jsonObject.put("transactions", transactions.stream().map(Transaction::toJsonObject).toList());
        jsonObject.put("timestamp", timestamp.toString());
        return jsonObject;
    }

    public String getHash() {
        return hash;
    }

    private String hashTransactions() {
        try {
            StringBuilder data = new StringBuilder();
            for (Transaction transaction : transactions) {
                data.append(transaction.toString());
            }

            // Get an instance of SHA-256
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            // Compute the hash
            byte[] hashBytes = digest.digest(data.toString().getBytes());

            // Convert the hash bytes to a hexadecimal string
            StringBuilder hash = new StringBuilder();
            for (byte b : hashBytes) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hash.append('0');
                hash.append(hex);
            }

            return hash.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not found", e);
        }
    }

    @Override
    public String toString() {
        return "Block{" +
                "index=" + index +
                ", hash='" + hash + '\'' +
                ", previousHash='" + previousHash + '\'' +
                ", transactions=" + transactions +
                '}';
    }

    public String getIndex() {
        return index.toString();
    }

}