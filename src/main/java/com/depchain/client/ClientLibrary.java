package com.depchain.client;
import com.depchain.lib.network.PerfectLink;
import com.depchain.lib.util.Tuple;
import com.depchain.lib.client.ClientCommunication.*;
import com.depchain.lib.crypto.CryptoLib;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.net.InetAddress;
import java.nio.file.Files;
import java.security.*;
import java.security.KeyStore.Entry;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

public class ClientLibrary {

    private final List<NodeInfo> nodeInfos = new ArrayList<>();

    private final AtomicInteger requestId = new AtomicInteger(0);
    
    private final CountDownLatch latch;
    private int exitCounter = 0;
    private final int byzQuorum;

    private String behavior;
    
    // MY INFO
    private String name;
    private String address;
    private PrivateKey privateKey;
    private PublicKey publicKey;

    // OTHER CLIENTS INFO : <name, address>
    private final Map<String, String> clients = new HashMap<>();

    // This map is used to store the response count from the nodes
    // Request id => response count latch
    private final Map<Integer, CountDownLatch> transactionResponses = new HashMap<>();

    public ClientLibrary(JSONObject config, int port, String name, String behavior) throws Exception {
        this.name = name;
        this.behavior = behavior;
        JSONArray nodesArray = config.getJSONArray("nodes");
        latch = new CountDownLatch(nodesArray.length());

        // fetch client info
        JSONArray cs = config.getJSONArray("clients");
        for(int i = 0; i < cs.length(); i++) {
            JSONObject c = cs.getJSONObject(i);
            // fetch his info
            String n = c.getString("name");
            if(n.equals(name)) {
                this.address = c.getString("account_address");
                // VERIFY IF IT WORKS
                String clientKeyPath = c.getString("keys") + File.separator + name + "_private.der";
                privateKey = loadPrivateKey(clientKeyPath);
                String clientPubKeyPath = c.getString("keys") + File.separator + name + "_public.der";
                publicKey = loadPublicKey(clientPubKeyPath);
            // fetch other client info
            } else {
                String address = c.getString("account_address");
                clients.put(n, address);
            }
        }

        // fetch node info
        for(int i = 0; i < nodesArray.length(); i++) {
            JSONObject node = nodesArray.getJSONObject(i);
            NodeInfo nodeInfo = new NodeInfo();
            nodeInfo.nodeId = node.getInt("id");
            nodeInfo.socketAddress = new Tuple<>(node.getString("address"), node.getInt("port"));

            String pubKeyPath = node.getString("keys") + File.separator + "node_" + i + "_public.der";
            try {
                nodeInfo.publicKey = loadPublicKey(pubKeyPath);
            } catch (Exception e) {
                System.out.println("Error loading public key: " + pubKeyPath + " for node " + i);
                System.out.println(e.getMessage());
            }
            try {
                nodeInfo.perfectLink = new PerfectLink(
                        nodeInfo.nodeId,
                        InetAddress.getByName(nodeInfo.socketAddress.x),
                        port + nodeInfo.nodeId,
                        nodeInfo.socketAddress.y + 999,
                        this::onReceive,
                        null
                );
                establishConnection(nodeInfo.perfectLink);
            } catch (Exception e) {
                System.out.println("Error creating perfect link for node " + i);
                System.out.println(e.getMessage());
            }

            nodeInfos.add(nodeInfo);
        }
        int faultyNodes = (nodeInfos.size() - 1) / 3;
        byzQuorum = 2* faultyNodes + 1;
        latch.await();
    }

    private void onReceive(int channelId, Object message, InetAddress address, int port) {
        if (!(message instanceof SignedClientMessage clientMessage)) {
            System.out.println("Received invalid message from node " + channelId);
            return;
        }

        switch (clientMessage.type) {
            case "HELLO" -> {
                System.out.println("[i] Received HELLO message from node with reqId " + clientMessage.requestId);
                int receivedReqId = (int) clientMessage.content;
                requestId.set(receivedReqId);
                latch.countDown();
                System.out.println("[i] Received HELLO message from node " + channelId);
            }
            case "TRANSACTION_RESPONSE" -> {
                int reqId = clientMessage.requestId;
                CountDownLatch response = transactionResponses.get(reqId);
                if (response == null)
                    return;

                String messageContent = (String) clientMessage.content;

                response.countDown();
                if (response.getCount() == 0) {
                    System.out.print("[i] Request " + clientMessage.requestId + ": " + messageContent + "\nGroup4@DepChain~$ ");
                }
            }
            case "EXIT_RESPONSE" -> {
                exitCounter++;
                if (exitCounter >= nodeInfos.size()) {
                    System.out.println("[i] All nodes are disconnected");
                    System.exit(0);
                }
            }
        }
    }

// ################################ DEPCOIN #######################################

    public void sendDepCoin(long amount, String to) {
        String addressReceiver;
        System.out.println("Sending " + amount + " DEPCOIN to " + to);
        if(this.name.equals(to)) {
            System.out.println("Sending to myself");
            addressReceiver = this.address;
        } else {
            System.out.println("Sending to " + to);
            addressReceiver = clients.get(to);
        }
        
        // TODO - isto faz-se aqui?
        if(addressReceiver == null) {
            System.out.println("[!] Invalid Operation: Client " + to + " not found");
            return;
        }
        int reqId = requestId.incrementAndGet();

        String data = "DEPCOIN SEND " + amount + " " + addressReceiver;

        SignedClientMessage signedMessage = new SignedClientMessage(
                "TRANSACTION",
                data,
                reqId,
                address,
                this.privateKey
        );

        if(this.behavior.equals("FAKE_SIGNATURE")) {
            signedMessage.signature = "FAKE_SIGNATURE";
        }

        for(NodeInfo nodeInfo : nodeInfos) {
            try {
                nodeInfo.perfectLink.send(signedMessage);
            } catch (Exception e) {
                System.out.println("[!] Error sending message to node " + nodeInfo.nodeId + ": " + e.getMessage());
            }
        }
        System.out.println("[√] Request " + reqId + " sent for processing");

        CountDownLatch lock = new CountDownLatch(byzQuorum);
        transactionResponses.put(reqId, lock);

        // wait for 2f+1 affirmative responses
        try {
            lock.await();
        } catch (InterruptedException e) {
            System.out.println("[!] Error waiting for responses from the nodes");
        }

        // remove the response count from the map
        transactionResponses.remove(reqId);
    }

    public void getDepCoinBalance() {
        int reqId = requestId.incrementAndGet();
        String data = "DEPCOIN BALANCE";

        SignedClientMessage signedMessage = new SignedClientMessage(
                "TRANSACTION",
                data,
                reqId,
                address,
                this.privateKey
        );
        if(this.behavior.equals("FAKE_SIGNATURE")) {
            signedMessage.signature = "FAKE_SIGNATURE";
        }
        for(NodeInfo nodeInfo : nodeInfos) {
            try {
                nodeInfo.perfectLink.send(signedMessage);
            } catch (Exception e) {
                System.out.println("[!] Error sending message to node " + nodeInfo.nodeId + ": " + e.getMessage());
            }
        }
        System.out.println("[√] Request " + reqId + " sent for processing");

        CountDownLatch lock = new CountDownLatch(byzQuorum);
        transactionResponses.put(reqId, lock);

        // wait for 2f+1 affirmative responses
        try {
            lock.await();
        } catch (InterruptedException e) {
            System.out.println("[!] Error waiting for responses from the nodes");
        }

        // remove the response count from the map
        transactionResponses.remove(reqId);
        
    }

// ################################ ISTCOIN #######################################

    public void transferISTCoin(long amount, String to) {
        String addressReceiver;
        if(this.name.equals(to)) {
            addressReceiver = this.address;
        } else {
            addressReceiver = clients.get(to);
        }
        
        if(addressReceiver == null) {
            System.out.println("[!] Invalid Operation: Client " + to + " not found");
            return;
        }
        int reqId = requestId.incrementAndGet();

        String data = "ISTCOIN TRANSFER " + amount + " " + addressReceiver;

        SignedClientMessage signedMessage = new SignedClientMessage(
                "TRANSACTION",
                data,
                reqId,
                address,
                this.privateKey
        );
        if(this.behavior.equals("FAKE_SIGNATURE")) {
            signedMessage.signature = "FAKE_SIGNATURE";
        }
        for(NodeInfo nodeInfo : nodeInfos) {
            try {
                nodeInfo.perfectLink.send(signedMessage);
            } catch (Exception e) {
                System.out.println("[!] Error sending message to node " + nodeInfo.nodeId + ": " + e.getMessage());
            }
        }
        System.out.println("[√] Request " + reqId + " sent for processing");

        CountDownLatch lock = new CountDownLatch(byzQuorum);
        transactionResponses.put(reqId, lock);

        // wait for 2f+1 affirmative responses
        try {
            lock.await();
        } catch (InterruptedException e) {
            System.out.println("[!] Error waiting for responses from the nodes");
        }

        // remove the response count from the map
        transactionResponses.remove(reqId);
    }

    public void getISTCoinBalance(String target) {
        
        String targetAddress;
        if(this.name.equals(target)) {
            targetAddress = this.address;
        } else {
            targetAddress = clients.get(target);
        }


        if(targetAddress == null) {
            System.out.println("[!] Invalid Operation: Client " + target + " not found");
            return;
        }
        int reqId = requestId.incrementAndGet();

        String data = "ISTCOIN BALANCE_OF " + targetAddress;

        SignedClientMessage signedMessage = new SignedClientMessage(
                "TRANSACTION",
                data,
                reqId,
                address,
                this.privateKey
        );
        if(this.behavior.equals("FAKE_SIGNATURE")) {
            signedMessage.signature = "FAKE_SIGNATURE";
        }
        for(NodeInfo nodeInfo : nodeInfos) {
            try {
                nodeInfo.perfectLink.send(signedMessage);
            } catch (Exception e) {
                System.out.println("[!] Error sending message to node " + nodeInfo.nodeId + ": " + e.getMessage());
            }
        }
        System.out.println("[√] Request " + reqId + " sent for processing");

        CountDownLatch lock = new CountDownLatch(byzQuorum);
        transactionResponses.put(reqId, lock);

        // wait for 2f+1 affirmative responses
        try {
            lock.await();
        } catch (InterruptedException e) {
            System.out.println("[!] Error waiting for responses from the nodes");
        }

        // remove the response count from the map
        transactionResponses.remove(reqId);
    }

    public void approveISTCoin(long amount, String to) {

        String addressReceiver;
        if(this.name.equals(to)) {
            addressReceiver = this.address;
        } else {
            addressReceiver = clients.get(to);
        }
        
        if(addressReceiver == null) {
            System.out.println("[!] Invalid Operation: Client " + to + " not found");
            return;
        }
        int reqId = requestId.incrementAndGet();

        String data = "ISTCOIN APPROVE " + amount + " " + addressReceiver;

        SignedClientMessage signedMessage = new SignedClientMessage(
                "TRANSACTION",
                data,
                reqId,
                address,
                this.privateKey
        );
        if(this.behavior.equals("FAKE_SIGNATURE")) {
            signedMessage.signature = "FAKE_SIGNATURE";
        }
        for(NodeInfo nodeInfo : nodeInfos) {
            try {
                nodeInfo.perfectLink.send(signedMessage);
            } catch (Exception e) {
                System.out.println("[!] Error sending message to node " + nodeInfo.nodeId + ": " + e.getMessage());
            }
        }
        System.out.println("[√] Request " + reqId + " sent for processing");

        CountDownLatch lock = new CountDownLatch(byzQuorum);
        transactionResponses.put(reqId, lock);

        // wait for 2f+1 affirmative responses
        try {
            lock.await();
        } catch (InterruptedException e) {
            System.out.println("[!] Error waiting for responses from the nodes");
        }

        // remove the response count from the map
        transactionResponses.remove(reqId);
    }

    public void getISTCoinAllowance(String owner, String spender) {

        String ownerAdress;
        if(this.name.equals(owner)) {
            ownerAdress = this.address;
        } else {
            ownerAdress = clients.get(owner);
        }

        String spenderAdress;
        if(this.name.equals(spender)) {
            spenderAdress = this.address;
        } else {
            spenderAdress = clients.get(spender);
        }
        
        if(ownerAdress == null) {
            System.out.println("[!] Invalid Operation: Client " + owner + " not found");
            return;
        }

        if(spenderAdress == null) {
            System.out.println("[!] Invalid Operation: Client " + spender + " not found");
            return;
        }

        int reqId = requestId.incrementAndGet();

        String data = "ISTCOIN ALLOWANCE " + ownerAdress + " " + spenderAdress;

        SignedClientMessage signedMessage = new SignedClientMessage(
                "TRANSACTION",
                data,
                reqId,
                address,
                this.privateKey
        );

        for(NodeInfo nodeInfo : nodeInfos) {
            try {
                nodeInfo.perfectLink.send(signedMessage);
            } catch (Exception e) {
                System.out.println("[!] Error sending message to node " + nodeInfo.nodeId + ": " + e.getMessage());
            }
        }
        System.out.println("[√] Request " + reqId + " sent for processing");

        CountDownLatch lock = new CountDownLatch(byzQuorum);
        transactionResponses.put(reqId, lock);

        // wait for 2f+1 affirmative responses
        try {
            lock.await();
        } catch (InterruptedException e) {
            System.out.println("[!] Error waiting for responses from the nodes");
        }

        // remove the response count from the map
        transactionResponses.remove(reqId);
    }

    public void transferFromISTCoin(long amount, String from, String to) {

        String fromAddress;
        if(this.name.equals(from)) {
            fromAddress = this.address;
        } else {
            fromAddress = clients.get(from);
        }

        String toAddrress;
        if(this.name.equals(to)) {
            toAddrress = this.address;
        } else {
            toAddrress = clients.get(to);
        }
        
        if(fromAddress == null) {
            System.out.println("[!] Invalid Operation: Client " + to + " not found");
            return;
        }
        if(toAddrress == null) {
            System.out.println("[!] Invalid Operation: Client " + from + " not found");
            return;
        }

        int reqId = requestId.incrementAndGet();

        String data = "ISTCOIN TRANSFER_FROM " + amount + " " + fromAddress + " " + toAddrress;

        SignedClientMessage signedMessage = new SignedClientMessage(
                "TRANSACTION",
                data,
                reqId,
                address,
                this.privateKey
        );
        for(NodeInfo nodeInfo : nodeInfos) {
            try {
                nodeInfo.perfectLink.send(signedMessage);
            } catch (Exception e) {
                System.out.println("[!] Error sending message to node " + nodeInfo.nodeId + ": " + e.getMessage());
            }
        }
        System.out.println("[√] Request " + reqId + " sent for processing");

        CountDownLatch lock = new CountDownLatch(byzQuorum);
        transactionResponses.put(reqId, lock);

        // wait for 2f+1 affirmative responses
        try {
            lock.await();
        } catch (InterruptedException e) {
            System.out.println("[!] Error waiting for responses from the nodes");
        }

        // remove the response count from the map
        transactionResponses.remove(reqId);
    }

// ################################ BLACKLIST #######################################

    public void addToBlacklist(String target) {

        String targetAddress;
        if(this.name.equals(target)) {
            targetAddress = this.address;
        } else {
            targetAddress = clients.get(target);
        }

        if(targetAddress == null) {
            System.out.println("[!] Invalid Operation: Client " + target + " not found");
            return;
        }

        String data = "BLACKLIST ADD " + targetAddress;
        
        int reqId = requestId.incrementAndGet();
        SignedClientMessage signedMessage = new SignedClientMessage(
            "TRANSACTION",
            data,
            reqId,
            this.address,
            this.privateKey
            );
        for(NodeInfo nodeInfo : nodeInfos) {
            try {
                nodeInfo.perfectLink.send(signedMessage);
            } catch (Exception e) {
                System.out.println("[!] Error sending message to node " + nodeInfo.nodeId + ": " + e.getMessage());
            }
        }
        System.out.println("[√] Request " + reqId + " sent for processing");

        CountDownLatch lock = new CountDownLatch(byzQuorum);
        transactionResponses.put(reqId, lock);

        try {
            lock.await();
        } catch (InterruptedException e) {
            System.out.println("[!] Error waiting for responses from the nodes");
        }

        transactionResponses.remove(reqId);
    }

    public void isBlacklisted(String target) {
        String targetAddress;
        if(this.name.equals(target)) {
            targetAddress = this.address;
        } else {
            targetAddress = clients.get(target);
        }

        if (targetAddress == null) {
            System.out.println("[!] Invalid Operation: Client " + target + " not found");
            return;
        }

        String data = "BLACKLIST IS_BLACKLISTED " + targetAddress;

        int reqId = requestId.incrementAndGet();
        SignedClientMessage signedMessage = new SignedClientMessage(
                "TRANSACTION",
                data,
                reqId,
                this.address,
                this.privateKey
        );

        for(NodeInfo nodeInfo : nodeInfos) {
            try {
                nodeInfo.perfectLink.send(signedMessage);
            } catch (Exception e) {
                System.out.println("[!] Error sending message to node " + nodeInfo.nodeId + ": " + e.getMessage());
            }
        }

        System.out.println("[√] Request " + reqId + " sent for processing");

        CountDownLatch lock = new CountDownLatch(byzQuorum);
        transactionResponses.put(reqId, lock);

        try {
            lock.await();
        } catch (InterruptedException e) {
            System.out.println("[!] Error waiting for responses from the nodes");
        }

        transactionResponses.remove(reqId);


    }

    public void removeFromBlacklist(String target) {
        String targetAddress;
        if(this.name.equals(target)) {
            targetAddress = this.address;
        } else {
            targetAddress = clients.get(target);
        }

        if(targetAddress == null) {
            System.out.println("[!] Invalid Operation: Client " + target + " not found");
            return;
        }

        String data = "BLACKLIST REMOVE " + targetAddress;
        
        int reqId = requestId.incrementAndGet();
        SignedClientMessage signedMessage = new SignedClientMessage(
            "TRANSACTION",
            data,
            reqId,
            this.address,
            this.privateKey
            );
        for(NodeInfo nodeInfo : nodeInfos) {
            try {
                nodeInfo.perfectLink.send(signedMessage);
            } catch (Exception e) {
                System.out.println("[!] Error sending message to node " + nodeInfo.nodeId + ": " + e.getMessage());
            }
        }
        System.out.println("[√] Request " + reqId + " sent for processing");

        CountDownLatch lock = new CountDownLatch(byzQuorum);
        transactionResponses.put(reqId, lock);

        try {
            lock.await();
        } catch (InterruptedException e) {
            System.out.println("[!] Error waiting for responses from the nodes");
        }

        transactionResponses.remove(reqId);
    }

// ################################ OTHER #######################################

    public void exit() {
        SignedClientMessage exitMessage = new SignedClientMessage(
                "EXIT",
                null,
                requestId.get(),
                address,
                privateKey
        );
        for(NodeInfo nodeInfo : nodeInfos) {
            try {
                nodeInfo.perfectLink.send(exitMessage);
            } catch (Exception e) {
                System.out.println("[!] Error sending goodbye to node " + nodeInfo.nodeId);
                System.out.println(e.getMessage());
            }
        }
    }

    private void establishConnection(PerfectLink link) throws Exception {
        SignedClientMessage helloMessage = new SignedClientMessage(
                "HELLO",
                null,
                requestId.get(),
                address,
                privateKey
        );
        System.out.println("[i] Sending HELLO message to node " + helloMessage);
        link.send(helloMessage);
    }

    private static PrivateKey loadPrivateKey(String privateKeyPath) throws Exception {
        byte[] keyBytes = Files.readAllBytes(new File(privateKeyPath).toPath());
        PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(keyBytes);
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        return keyFactory.generatePrivate(keySpec);
    }

    private static PublicKey loadPublicKey(String publicKeyPath) throws Exception {
        byte[] keyBytes = Files.readAllBytes(new File(publicKeyPath).toPath());
        X509EncodedKeySpec keySpec = new X509EncodedKeySpec(keyBytes);
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        return keyFactory.generatePublic(keySpec);
    }

    private static class NodeInfo {
        public Tuple<String, Integer> socketAddress;
        public PublicKey publicKey;
        public int nodeId;
        public PerfectLink perfectLink;
    }

}
