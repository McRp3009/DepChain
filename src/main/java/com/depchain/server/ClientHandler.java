package com.depchain.server;

import com.depchain.lib.ClientInfo;
import com.depchain.lib.DataContainer;
import com.depchain.lib.client.ClientCommunication.*;
import com.depchain.lib.crypto.CryptoLib;
import com.depchain.lib.network.PerfectLink;
import com.depchain.server.transactions.BatchInfo;
import com.depchain.server.transactions.Transaction;

import java.io.IOException;
import java.net.InetAddress;
import java.security.PublicKey;
import java.util.*;

import javax.xml.crypto.Data;

public class ClientHandler {

    private static final int BATCHING_AMOUNT = 1;

    // Established links that aren't yet associated with a client
    private final Map<Integer, PerfectLink> unassociatedLinks = new HashMap<>();

    private final NodeListener listener;

    // Requests that are being processed
    // Consensus ID => Client Request
    private final Map<Integer, List<SignedClientMessage>> pendingRequests = new HashMap<>();

    // private final AtomicInteger consensusId = new AtomicInteger(0);

    // Transaction Queue
    private final Queue<SignedClientMessage> queue = new LinkedList();

    private DataContainer container = DataContainer.getInstance();

    public interface NodeListener {
        int onBatching(List<Transaction> transactions, List<Integer> timestamps, List<String> signatures);
    }

    public ClientHandler(int port, NodeListener listener) {
        this.listener = listener;
        new ClientConnHandler(port, this::onNewConnection, this::onReceive);
    }

    private void onReceive(int channelId, Object message, InetAddress address, int port) {
        if (!(message instanceof SignedClientMessage signedClientMessage)) {
            System.out.println("[CliHand] Received message is not a ClientMessage");
            return;
        }

        if(signedClientMessage.content != null) {
            
            String c = signedClientMessage.content.toString() + signedClientMessage.requestId;
            String s = signedClientMessage.signature;
            PublicKey publicKey = container.clientInfos.get(signedClientMessage.address).publicKey;
    
            try {
                if(!CryptoLib.verifySignature(c, s, publicKey)) {
                    System.out.println("[CliHand] Invalid signature for message " + signedClientMessage);
                    return;
                }
            } catch (Exception e) {
                return;
            }
        }
        switch (signedClientMessage.type) {
            case "HELLO" -> respondHandshake(channelId, signedClientMessage);
            case "TRANSACTION" -> handleTransaction(signedClientMessage);
            // case "APPEND" -> respondAppend(signedClientMessage);
            case "EXIT" -> respondExit(signedClientMessage);
        }
    }

    private void handleTransaction(SignedClientMessage message) {
        ClientInfo clientInfo = container.clientInfos.get(message.address);
        if (clientInfo == null || clientInfo.link == null) {
            return;
        }
        System.out.println("[CliHand handleTransaction] Client info receivedReqId - " + clientInfo.receivedReqId);
        synchronized (clientInfo) { // o msm cliente so pode entrar de cada vez
            clientInfo.receivedReq.add(message);
            // Sort the requests by their ID in increasing order
            clientInfo.receivedReq.sort(Comparator.comparingInt(m -> m.requestId));

            Iterator<SignedClientMessage> it = clientInfo.receivedReq.iterator();
            while (it.hasNext()) {
                SignedClientMessage msg = it.next();

                // If the ID of the request is not the expected next one
                if (msg.requestId != clientInfo.receivedReqId + 1)
                    // Stop
                    break;

                synchronized (queue) { // so um client entra
                    queue.add(msg);                    
                    if(queue.size() == BATCHING_AMOUNT) {
                        List<SignedClientMessage> messages = new ArrayList<>(queue);
                        List<Transaction> transactions = new ArrayList<>();
                        List<Integer> requestIds = new ArrayList<>();
                        List<String> signatures = new ArrayList<>();
                        for(SignedClientMessage m : messages) {
                            String data = (String) m.content;
                            String address = m.address;
                            Transaction transaction = new Transaction(address, data);
                            transactions.add(transaction);
                            requestIds.add(m.requestId);
                            signatures.add(m.signature);
                        }
                        int consensusId = listener.onBatching(transactions, requestIds, signatures);
                        pendingRequests.put(consensusId, messages);
                        queue.clear();
                    }
                }

                it.remove();
                clientInfo.receivedReqId++;
            }
        }
    }


    public void notifyClients(int consensusId, int index, List<String> results) {

        List<SignedClientMessage> messages = pendingRequests.get(consensusId);
        if (messages == null || messages.isEmpty()) {
            return;
        }

        for (int i = 0; i < messages.size(); i++) {
            SignedClientMessage message = messages.get(i);
            String result = results.get(i);
            ClientInfo clientInfo = container.clientInfos.get(message.address);
            if (clientInfo == null || clientInfo.link == null) {
                return;
            }
            SignedClientMessage response = new SignedClientMessage(
                "TRANSACTION_RESPONSE",
                "Appended at index " + index + "\n - " + result,
                message.requestId,
                message.address,
                null
            );
            try {
                clientInfo.link.send(response);
            } catch (IOException e) {
                System.out.println(e.getMessage());
            }
        }
        
    }

    /**
     * Register a new unidentified connection with the server
     * @param connectionId Connection ID
     * @param link Link to the client
     */
    public void onNewConnection(int connectionId, PerfectLink link) {
        unassociatedLinks.put(connectionId, link);
        System.out.println("[CliHand] New connection established with ID " + connectionId);
    }

    public void onRequestAborted(int consensusId) {
        // Try to retrieve the client request associated with the consensus
        List<SignedClientMessage> messages = pendingRequests.get(consensusId);
        if (messages == null || messages.isEmpty()) {
            return;
        }

        for(SignedClientMessage message : messages) {

            ClientInfo clientInfo = container.clientInfos.get(message.address);
            if (clientInfo == null || clientInfo.link == null) {
                return;
            }

            synchronized (clientInfo) {
                SignedClientMessage response = new SignedClientMessage(
                        "TRANSACTION_RESPONSE",
                        "Operation aborted",
                        message.requestId,
                        message.address,
                        null
                );
                try {
                    clientInfo.link.send(response);
                } catch (IOException e) {
                    System.out.println(e.getMessage());
                }
            }

        }

    }

    private void respondHandshake(int connectionId, SignedClientMessage message) {

        System.out.println("[CliHand] Responding to handshake\n " + message);
        // Try to retrieve the info of the client
        ClientInfo clientInfo = container.clientInfos.get(message.address);
        // If the client is not registered, create a new entry
        if (clientInfo == null) {
            System.out.println("[CliHand] Invalid Client - " + clientInfo);
            return;
        } else {
            // If the client is already registered, update the link
            clientInfo.link = unassociatedLinks.get(connectionId);
            unassociatedLinks.remove(connectionId);
        }
        System.out.println("[CliHand - respondHandshake] Client info receivedReqId - " + clientInfo.receivedReqId);

        // Respond to the handshake
        SignedClientMessage response = new SignedClientMessage(
                "HELLO",
                clientInfo.receivedReqId,
                message.requestId,
                message.address,
                null
        );
        try {
            clientInfo.link.send(response);
        } catch (IOException e) {
            System.out.println(e.getMessage());
        }
    }

    private void respondExit(ClientMessage message) {
        ClientInfo clientInfo = container.clientInfos.get(message.address);
        if (clientInfo == null || clientInfo.link == null) {
            return;
        }

        SignedClientMessage response = new SignedClientMessage(
                "EXIT_RESPONSE",
                null,
                message.requestId,
                message.address,
                null
        );
        try {
            clientInfo.link.send(response);
            Thread.sleep(2000);
            clientInfo.link.stop();
            clientInfo.link = null;
        } catch (Exception e) {
            System.out.println(e.getMessage());
        }
    }

}
