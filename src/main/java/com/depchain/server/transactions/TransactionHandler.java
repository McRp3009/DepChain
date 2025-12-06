package com.depchain.server.transactions;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.json.JSONArray;
import org.json.JSONObject;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.apache.tuweni.bytes.Bytes;
import org.apache.tuweni.units.bigints.UInt256;
import org.bouncycastle.asn1.dvcs.Data;
import org.hyperledger.besu.datatypes.Address;
import org.hyperledger.besu.datatypes.Wei;
import org.hyperledger.besu.evm.*;
import org.hyperledger.besu.evm.account.Account;
import org.hyperledger.besu.evm.account.MutableAccount;
import org.hyperledger.besu.evm.fluent.EVMExecutor;
import org.hyperledger.besu.evm.fluent.SimpleWorld;
import org.hyperledger.besu.evm.tracing.StandardJsonTracer;
import com.depchain.lib.ClientInfo;
import com.depchain.lib.DataContainer;
import com.depchain.server.ContractInfo;

public class TransactionHandler {

    private EVMExecutor executor;
    private ByteArrayOutputStream byteArrayOutputStream;
    private SimpleWorld world;

    private DataContainer dataContainer = DataContainer.getInstance();

    private final String GENESIS_DIR = "genesis";
    private final String GENESIS_FILE = "genesis.json";
    private final String STATE_DIR = "state";
    private final String STATE_PATH = "state.json";

    public TransactionHandler() {

        // le genesis OU state files
        byteArrayOutputStream = new ByteArrayOutputStream();
        PrintStream printStream = new PrintStream(byteArrayOutputStream);
        StandardJsonTracer tracer = new StandardJsonTracer(printStream, true, true, true, true);
        world = new SimpleWorld();
        executor = EVMExecutor.evm(EvmSpecVersion.CANCUN);
        executor.tracer(tracer);
        executor.worldUpdater(world.updater());
        executor.commitWorldState();

        Path directoryPath = Paths.get("state");
        Path filePath = directoryPath.resolve("node_" + dataContainer.nodeId + "_" + STATE_PATH);

        if(filePath.toFile().exists()) {
            readStateFile();
        } else {
            readGenesisFile();
        }

    }

    private void readGenesisFile() {

        Path filePath = Paths.get(GENESIS_DIR, GENESIS_FILE);
        String content;
        try {
            content = Files.readString(filePath);
        } catch (IOException e) {
            e.printStackTrace();
            throw new RuntimeException("Error reading genesis file");
        }      

        JSONObject genesis = new JSONObject(content);
        JSONArray states = genesis.getJSONArray("state");
        dataContainer.contractInfos = new HashMap<>();
        for(int i = 0; i < states.length(); i++) {
            JSONObject state = states.getJSONObject(i);
            String account_type = state.getString("account_type");
            String address = state.getString("address");
            Address a = Address.fromHexString(address);
            if(account_type.equals("EOA")) {
                dataContainer.clientInfos.get(address).balance = state.getInt("balance");
                dataContainer.clientInfos.get(address).worldAddress = a;
                world.createAccount(a);
            } else if(account_type.equals("SMART_CONTRACT")) {
                ContractInfo contractInfo = new ContractInfo();
                contractInfo.name = state.getString("name");
                contractInfo.address = a;
                contractInfo.deployCode = state.getString("deploy_code");
                contractInfo.runtimeCode = state.getString("runtime_code");
                dataContainer.contractInfos.put(state.getString("name"), contractInfo);
                
                MutableAccount account = world.createAccount(a);
                account.setCode(Bytes.fromHexString(state.getString("runtime_code")));
                world.commit();
                
                if(state.getString("name").equals("BLACKLIST")) {
                    JSONObject storageObject = state.getJSONObject("storage");
                    executor.code(Bytes.fromHexString(contractInfo.deployCode));
                    String adminAddress = storageObject.getString("admin");
                    Address admin = Address.fromHexString(adminAddress);
                    executor.sender(admin);
                    executor.receiver(a);
                    executor.execute();

                } else if(state.getString("name").equals("ISTCOIN")) {
                    contractInfo.ownerAddress = Address.fromHexString(state.getString("owner_address"));
                    String ownerAddress = state.getString("owner_address");
                    Address owner = Address.fromHexString(ownerAddress);
                    Address blacklistAddress = dataContainer.contractInfos.get("BLACKLIST").address;
                    executor.code(Bytes.fromHexString(contractInfo.deployCode + EVMUtils.padHexStringTo256Bit(blacklistAddress.toString().substring(2))));
                    executor.sender(owner);
                    executor.receiver(a);
                    executor.execute();
                } else {
                    throw new RuntimeException("Invalid smart contract type");
                }

            } else {
                throw new RuntimeException("Invalid account type");
            }

        }

    }

    private void readStateFile() {

        DataContainer dataContainer = DataContainer.getInstance();
        dataContainer.contractInfos = new HashMap<>();

        Path filePath = Paths.get(STATE_DIR, "node_" + dataContainer.nodeId + "_" + STATE_PATH);
        String content;
        try {
            content = Files.readString(filePath);
            // System.out.println("Content: " + content);
        } catch (IOException e) {
            e.printStackTrace();
            throw new RuntimeException("Error reading genesis file");
        }      

        JSONObject root = new JSONObject(content);
        JSONArray states = root.getJSONArray("state");

        for(int i = 0; i < states.length(); i++) {
            JSONObject state = states.getJSONObject(i);
            String account_type = state.getString("account_type");
            String address = state.getString("address");            

            if(account_type.equals("EOA")) {
                ClientInfo clientInfo = dataContainer.clientInfos.get(address);
                clientInfo.address = address;
                clientInfo.balance = state.getLong("balance");
                clientInfo.worldAddress = Address.fromHexString(address);
                world.createAccount(clientInfo.worldAddress);
                dataContainer.clientInfos.put(address, clientInfo);
            } else if(account_type.equals("SMART_CONTRACT")) {
                ContractInfo contractInfo = new ContractInfo();
                contractInfo.name = state.getString("name");
                contractInfo.address = Address.fromHexString(address);
                contractInfo.deployCode = state.getString("deploy_code");
                contractInfo.runtimeCode = state.getString("runtime_code");
                JSONObject storageObject = state.getJSONObject("storage");
                // account.setCode(Bytes.fromHexString(state.getString("runtime_code")));
                world.commit();
                if(state.getString("name").equals("ISTCOIN")) {
                    contractInfo.ownerAddress = Address.fromHexString(state.getString("owner_address"));
                    String ownerAddress = state.getString("owner_address");
                    Address owner = Address.fromHexString(ownerAddress);
                    Address blacklistAddress = dataContainer.contractInfos.get("BLACKLIST").address;
                    executor.code(Bytes.fromHexString(contractInfo.deployCode + EVMUtils.padHexStringTo256Bit(blacklistAddress.toString().substring(2))));
                    executor.sender(owner);
                    executor.receiver(contractInfo.address);
                    executor.execute();
                }

                MutableAccount account = world.getOrCreate(contractInfo.address);                
                Iterator<String> keys = storageObject.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    String value = storageObject.getString(key);
                    account.setStorageValue(UInt256.fromHexString(key), UInt256.fromHexString(value));
                }
                dataContainer.contractInfos.put(state.getString("name"), contractInfo);
            } else {
                throw new RuntimeException("Invalid account type");
            }
            
        }
        world.commit();
        // fetch all account sfrom world
        Collection<? extends Account> accounts = world.getTouchedAccounts();

        for(Account account : accounts) {
            System.out.println("Account: " + account.getAddress());
        }
    }

    private synchronized void saveStateFile() {
        
        DataContainer dataContainer = DataContainer.getInstance();
        Map<String, ClientInfo> clientInfos = dataContainer.clientInfos;
        Map<String, ContractInfo> contractInfos = dataContainer.contractInfos;

        JSONObject jsonObject = new JSONObject();
        JSONArray jsonArray = new JSONArray();

        for(String key : clientInfos.keySet()) {
            ClientInfo clientInfo = clientInfos.get(key);
            JSONObject eoaObject = new JSONObject();
            eoaObject.put("account_type", "EOA");
            eoaObject.put("address", clientInfo.address);
            eoaObject.put("balance", clientInfo.balance);
            jsonArray.put(eoaObject);
        }

        for(String k : contractInfos.keySet()) {
            ContractInfo contractInfo = contractInfos.get(k);
            JSONObject scObject = new JSONObject();
            scObject.put("account_type", "SMART_CONTRACT");
            scObject.put("name", contractInfo.name);
            scObject.put("address", contractInfo.address);
            scObject.put("deploy_code", contractInfo.deployCode);
            scObject.put("runtime_code", contractInfo.runtimeCode);
            if(contractInfo.name.equals("ISTCOIN")) {
                scObject.put("owner_address", contractInfo.ownerAddress);
            }
            JSONObject storageObject = new JSONObject();
            scObject.put("storage", storageObject);
            MutableAccount account = world.getAccount(contractInfo.address);
            account.getUpdatedStorage().forEach((key, value) -> {
                storageObject.put(key.toString(), value.toString());
            });

            jsonArray.put(scObject);
        }
        
        jsonObject.put("state", jsonArray);

        // write json to file
        Path directoryPath = Paths.get("state");
        try {
            Files.createDirectories(directoryPath); // Creates the directory if it doesn't exist
        } catch (IOException e) {
            e.printStackTrace();
            throw new RuntimeException("Error creating state directory");
        }

        // Write JSON to file
        Path filePath = directoryPath.resolve("node_" + dataContainer.nodeId + "_" + STATE_PATH);
        try {
            Files.writeString(filePath, jsonObject.toString(4));
        } catch (IOException e) {
            e.printStackTrace();
            throw new RuntimeException("Error writing state file");
        }
        
    }

    public List<String> runTransactions(BatchInfo batchInfo) {

        List<String> results = new ArrayList<>();

        for(int i = 0; i < batchInfo.transactions.size(); i++) {
            Transaction transaction = batchInfo.transactions.get(i);
            
            String data = transaction.data;

            String[] parts = data.split(" ");

            String service = parts[0];

            switch (service) {
                // String data = "DEPCOIN SEND " + amount + " " + addressReceiver;
                case "DEPCOIN" -> {
                    String operation = parts[1];
                    switch (operation) {
                        case "SEND" -> {
                            long amount = Long.parseLong(parts[2]);

                            if(amount <= 0) {
                                results.add("[ERROR] - Amount must be greater than 0");
                                break;
                            }

                            String addressReceiver = parts[3];
                            String addressSender = transaction.senderAddress;
                            if(dataContainer.clientInfos.containsKey(addressSender)) {
                                if(dataContainer.clientInfos.containsKey(addressReceiver)) {
                                    ClientInfo sender = dataContainer.clientInfos.get(addressSender);
                                    ClientInfo receiver = dataContainer.clientInfos.get(addressReceiver);
                                    if(sender.balance >= amount) {
                                        sender.balance -= amount;
                                        receiver.balance += amount;
                                        results.add("Transaction successful!");
                                    } else {
                                        results.add(
                                            "Transaction Failed:\n" + 
                                            " - [Reason] - Insufficient balance\n"
                                        );
                                    }
                                } else {
                                    results.add("[ERROR] - Receiver address not found");
                                }                          
                            } else {
                                results.add("[ERROR] - Sender address not found");
                            }
                        }
                        case "BALANCE" -> {
                            String addressSender = transaction.senderAddress;
                            if(dataContainer.clientInfos.containsKey(addressSender)) {
                                results.add("Balance: " + dataContainer.clientInfos.get(addressSender).balance);
                            } else {
                                results.add("[ERROR] - Address not found");
                            }
                        }
                        default -> {
                            return null;
                        }
                    }
                }
                case "ISTCOIN" -> {
                    String operation = parts[1];
                    switch (operation) {
                        case "TRANSFER" -> {
                            System.out.println("\n\n\n Tranfering ISTCoin");
                            try {
                                long amount = Long.parseLong(parts[2]);
                                if(amount <= 0) {
                                    results.add("[ERROR] - Amount must be greater than 0");
                                    break;
                                }
                                String addressReceiver = parts[3];
                                String addressSender = transaction.senderAddress;
                                if(dataContainer.clientInfos.containsKey(addressSender)) {
                                    if(dataContainer.clientInfos.containsKey(addressReceiver)) {
                                        String result = transfer(addressSender, addressReceiver, amount);
                                        results.add(result);
                                        System.out.println("    > Result: " + result + "\n\n\n");
                                    } else {
                                        results.add("[ERROR] - Receiver address not found");
                                    }                          
                                } else {
                                    results.add("[ERROR] - Sender address not found");
                                }
                            } catch (Exception e) {
                                System.out.println("Error: " + e.getMessage());
                                e.printStackTrace();
                            }
                        }
                        case "BALANCE_OF" -> {
                            String targetAddress = parts[2];
                            String sender = transaction.senderAddress;
                            String result = balanceOf(sender, targetAddress);
                            results.add(result);
                            System.out.println("    > Result: " + result + "\n\n\n");
                        }
                        case "APPROVE" -> {
                            String addressSender = transaction.senderAddress;
                            long amount = Long.parseLong(parts[2]);
                            String spender = parts[3];
                            if(dataContainer.clientInfos.containsKey(addressSender)) {
                                if(dataContainer.clientInfos.containsKey(spender)) {
                                    String result = approve(addressSender, spender, amount);
                                    results.add(result);
                                } else {
                                    results.add("[ERROR] - Receiver address not found");
                                }                          
                            } else {
                                results.add("[ERROR] - Sender address not found");
                            }
                            
                        }
                        case "ALLOWANCE" -> {
                            String owner = parts[2];
                            String spender = parts[3];
                            String sender = transaction.senderAddress;
                            if(dataContainer.clientInfos.containsKey(owner)) {
                                if(dataContainer.clientInfos.containsKey(spender)) {
                                    if(dataContainer.clientInfos.containsKey(sender)) {
                                        String result = allowence(sender, owner, spender);
                                        results.add(result);
                                    } else {
                                        results.add("[ERROR] - Sender address not found");
                                    }
                                } else {
                                    results.add("[ERROR] - Owner address not found");
                                }                          
                            } else {
                                results.add("[ERROR] - Spender address not found");
                            }
                        }
                        case "TRANSFER_FROM" -> {
                            long amount = Long.parseLong(parts[2]);
                            String from = parts[3];
                            String to = parts[4];
                            String sender = transaction.senderAddress;
                            if(dataContainer.clientInfos.containsKey(from)) {
                                if(dataContainer.clientInfos.containsKey(to)) {
                                    String result = transferFrom(sender, from, to, amount);
                                    results.add(result);
                                } else {
                                    results.add("[ERROR] - <To> address not found");
                                }                          
                            } else {
                                results.add("[ERROR] - >From> address not found");
                            }
                        }
                        default -> {
                            return null;
                        }
                    }
                    
                    // chamar evm e smart contracts

                }
                case "BLACKLIST" -> {
                    String operation = parts[1];
                    switch (operation) {
                        case "ADD" -> {
                            String addressSender = transaction.senderAddress;
                            String addressReceiver = parts[2];
                            if(dataContainer.clientInfos.containsKey(addressSender)) {
                                if(dataContainer.clientInfos.containsKey(addressReceiver)) {
                                    String result = addBlacklist(addressSender, addressReceiver);
                                    results.add(result);
                                } else {
                                    results.add("[ERROR] - Receiver address not found");
                                }                          
                            } else {
                                results.add("[ERROR] - Sender address not found");
                            }
                        }
                        case "REMOVE" -> {
                            String addressSender = transaction.senderAddress;
                            String addressReceiver = parts[2];
                            if(dataContainer.clientInfos.containsKey(addressSender)) {
                                if(dataContainer.clientInfos.containsKey(addressReceiver)) {
                                    String result = removeBlacklist(addressSender, addressReceiver);
                                    results.add(result);
                                } else {
                                    results.add("[ERROR] - Receiver address not found");
                                }                          
                            } else {
                                results.add("[ERROR] - Sender address not found");
                            }
                        }
                        case "IS_BLACKLISTED" -> {
                            String addressSender = transaction.senderAddress;
                            String addressReceiver = parts[2];
                            if(dataContainer.clientInfos.containsKey(addressSender)) {
                                if(dataContainer.clientInfos.containsKey(addressReceiver)) {
                                    String result = isBlacklisted(addressSender, addressReceiver);
                                    results.add(result);
                                } else {
                                    results.add("[ERROR] - Receiver address not found");
                                }                          
                            } else {
                                results.add("[ERROR] - Sender address not found");
                            }
                        }
                    }
                }
            
                default -> {
                    return null;
                }
            }


        }

        saveStateFile();

        return results;

    } 

    private String transferFrom(String sender, String from, String to, long amount) {
        String functionCode = FunctionIdentifier.codeFromName("TRANSFER_FROM");
        executor.code(Bytes.fromHexString(dataContainer.contractInfos.get("ISTCOIN").runtimeCode));
        executor.sender(dataContainer.clientInfos.get(sender).worldAddress);
        executor.receiver(dataContainer.contractInfos.get("ISTCOIN").address);
        executor.callData(Bytes.fromHexString(functionCode + EVMUtils.padHexStringTo256Bit(dataContainer.clientInfos.get(from).worldAddress.toString().substring(2)) + EVMUtils.padHexStringTo256Bit(dataContainer.clientInfos.get(to).worldAddress.toString().substring(2)) + EVMUtils.padHexStringTo256Bit(Long.toHexString(amount))));
        executor.execute();

        try {
            Boolean result = (Boolean) EVMUtils.extractResult(byteArrayOutputStream, "BOOLEAN");
            System.out.println("Result: " + result);
            if(result) {
                return "Transfer successful!";
            } else {
                return "Transfer failed!";
            }
        } catch (TransactionException e) {
            String revertReason = e.getMessage();
            System.out.println("Revert reason: " + revertReason);
            return "Transfer failed:\n - " + revertReason;
        }

        // fb8f41b2
        // fb8f41b23e99d2101d86da76cdfa87dd51c82ed07d3cb62cbc473e469dbc75c3
    }

    private String removeBlacklist(String senderAddress, String target) {
        String functionCode = FunctionIdentifier.codeFromName("REMOVE");
        executor.code(Bytes.fromHexString(dataContainer.contractInfos.get("BLACKLIST").runtimeCode));
        executor.sender(dataContainer.clientInfos.get(senderAddress).worldAddress);
        executor.receiver(dataContainer.contractInfos.get("BLACKLIST").address);
        executor.callData(Bytes.fromHexString(functionCode + EVMUtils.padHexStringTo256Bit(dataContainer.clientInfos.get(target).worldAddress.toString().substring(2))));
        executor.execute();

        try {
            Boolean result = (Boolean) EVMUtils.extractResult(byteArrayOutputStream, "BOOLEAN");
            System.out.println("Result: " + result);
            if(result) {
                return "Successfully removed from blacklist!";
            } else {
                return "Failed to remove from blacklist!";
            }
        } catch (TransactionException e) {
            String revertReason = e.getMessage();
            System.out.println("Revert reason: " + revertReason);
            return "Add to blacklist failed:\n - " + revertReason;
        }
    }

    private String isBlacklisted(String senderAddress, String target) {
        String functionCode = FunctionIdentifier.codeFromName("IS_BLACKLISTED");
        executor.code(Bytes.fromHexString(dataContainer.contractInfos.get("BLACKLIST").runtimeCode));
        executor.sender(dataContainer.clientInfos.get(senderAddress).worldAddress);
        executor.receiver(dataContainer.contractInfos.get("BLACKLIST").address);
        executor.callData(Bytes.fromHexString(functionCode + EVMUtils.padHexStringTo256Bit(dataContainer.clientInfos.get(target).worldAddress.toString().substring(2))));
        executor.execute();

        try {
            Boolean result = (Boolean) EVMUtils.extractResult(byteArrayOutputStream, "BOOLEAN");
            System.out.println("Result: " + result);
            if(result) {
                return "Target is blacklisted!";
            } else {
                return "Target is not blacklisted!";
            }
        } catch (TransactionException e) {
            String revertReason = e.getMessage();
            System.out.println("Revert reason: " + revertReason);
            return "Check blacklist failed:\n - " + revertReason;
        }
    }

    private String addBlacklist(String senderAddress, String target) {
        String functionCode = FunctionIdentifier.codeFromName("ADD");
        executor.code(Bytes.fromHexString(dataContainer.contractInfos.get("BLACKLIST").runtimeCode));
        executor.sender(dataContainer.clientInfos.get(senderAddress).worldAddress);
        executor.receiver(dataContainer.contractInfos.get("BLACKLIST").address);
        executor.callData(Bytes.fromHexString(functionCode + EVMUtils.padHexStringTo256Bit(dataContainer.clientInfos.get(target).worldAddress.toString().substring(2))));
        executor.execute();

        try {
            Boolean result = (Boolean) EVMUtils.extractResult(byteArrayOutputStream, "BOOLEAN");
            System.out.println("Result: " + result);
            if(result) {
                return "Successfully added to blacklist!";
            } else {
                return "Failed to add to blacklist!";
            }
        } catch (TransactionException e) {
            String revertReason = e.getMessage();
            System.out.println("Revert reason: " + revertReason);
            return "Add to blacklist failed:\n - " + revertReason;
        }
    }

    private String balanceOf(String sender, String targetAddress) {
        String functionCode = FunctionIdentifier.codeFromName("BALANCE_OF");
        executor.code(Bytes.fromHexString(dataContainer.contractInfos.get("ISTCOIN").runtimeCode));
        executor.sender(dataContainer.clientInfos.get(sender).worldAddress);
        executor.receiver(dataContainer.contractInfos.get("ISTCOIN").address);
        executor.callData(Bytes.fromHexString(functionCode + EVMUtils.padHexStringTo256Bit(dataContainer.clientInfos.get(targetAddress).worldAddress.toString().substring(2))));
        executor.execute();

        try {
            Long result = (Long) EVMUtils.extractResult(byteArrayOutputStream, "LONG");
            System.out.println("Result: " + result.toString());
            return "Balance = " + result.toString();
        } catch (TransactionException e) {
            String revertReason = e.getMessage();
            System.out.println("Revert reason: " + revertReason);
            return "Transfer failed:\n - " + revertReason;
        }
    
    }

    private String transfer(String addressSender, String addressReceiver, long amount) {
        String functionCode = FunctionIdentifier.codeFromName("TRANSFER");

        executor.code(Bytes.fromHexString(dataContainer.contractInfos.get("ISTCOIN").runtimeCode));
        executor.sender(dataContainer.clientInfos.get(addressSender).worldAddress);
        executor.receiver(dataContainer.contractInfos.get("ISTCOIN").address);
        executor.callData(Bytes.fromHexString(functionCode + EVMUtils.padHexStringTo256Bit(dataContainer.clientInfos.get(addressReceiver).worldAddress.toString().substring(2)) + EVMUtils.padHexStringTo256Bit(Long.toHexString(amount))));
        executor.execute();

        try {
            Boolean result = (Boolean) EVMUtils.extractResult(byteArrayOutputStream, "BOOLEAN");
            System.out.println("Result: " + result);
            if(result) {
                return "Transfer successful!";
            } else {
                return "Transfer failed!";
            }
        } catch (TransactionException e) {
            String revertReason = e.getMessage();
            System.out.println("Revert reason: " + revertReason);
            return "Transfer failed:\n - " + revertReason;

        }
        
    }
    
    private String approve(String addressSender, String spender, long amount) {
        String functionCode = FunctionIdentifier.codeFromName("APPROVE");
        executor.code(Bytes.fromHexString(dataContainer.contractInfos.get("ISTCOIN").runtimeCode));
        executor.sender(dataContainer.clientInfos.get(addressSender).worldAddress);
        executor.receiver(dataContainer.contractInfos.get("ISTCOIN").address);
        executor.callData(Bytes.fromHexString(functionCode + EVMUtils.padHexStringTo256Bit(dataContainer.clientInfos.get(spender).worldAddress.toString().substring(2)) + EVMUtils.padHexStringTo256Bit(Long.toHexString(amount))));
        executor.execute();

        try {
            Boolean result = (Boolean) EVMUtils.extractResult(byteArrayOutputStream, "BOOLEAN");
            System.out.println("Result: " + result);
            if(result) {
                return "Approve successful!";
            } else {
                return "Approve failed!";
            }
        } catch (TransactionException e) {
            String revertReason = e.getMessage();
            System.out.println("Revert reason: " + revertReason);
            return "Approve failed:\n - " + revertReason;
        }
    }

    private String allowence(String sender, String owner, String spender) {
        String functionCode = FunctionIdentifier.codeFromName("ALLOWANCE");
        executor.code(Bytes.fromHexString(dataContainer.contractInfos.get("ISTCOIN").runtimeCode));
        executor.sender(dataContainer.clientInfos.get(sender).worldAddress);
        executor.receiver(dataContainer.contractInfos.get("ISTCOIN").address);
        executor.callData(Bytes.fromHexString(functionCode + EVMUtils.padHexStringTo256Bit(dataContainer.clientInfos.get(owner).worldAddress.toString().substring(2)) + EVMUtils.padHexStringTo256Bit(dataContainer.clientInfos.get(spender).worldAddress.toString().substring(2))));
        executor.execute();

        try {
            Long result = (Long) EVMUtils.extractResult(byteArrayOutputStream, "LONG");
            System.out.println("Result: " + result.toString());
            return "Allowance = " + result.toString();
        } catch (TransactionException e) {
            String revertReason = e.getMessage();
            System.out.println("Revert reason: " + revertReason);
            return "Transfer failed:\n - " + revertReason;
        }
    }

}
