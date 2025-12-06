package com.depchain.lib.network;

import java.io.IOException;
import java.io.Serializable;
import java.net.InetAddress;
import java.net.SocketException;
import java.security.*;
import java.util.concurrent.atomic.AtomicInteger;

import com.depchain.lib.crypto.CryptoLib;

import javax.crypto.KeyAgreement;
import javax.crypto.spec.SecretKeySpec;

public class AuthenticatedPerfectLink {

    private final APLMessageListener listener;
    private final StubbornLink stubbornLink;

    private SecretKeySpec secret;

    private final AtomicInteger sentSeqNum = new AtomicInteger(0);
    private final AtomicInteger confirmedSeqNum = new AtomicInteger(0);
    private final AtomicInteger receivedSeqNum = new AtomicInteger(0);

    private final int senderId;
    private final int receiverId;

    private final PublicKey dstPubKey;
    private KeyPair keyPair;

    public interface APLMessageListener {
        void receive(int channelId, Object message, InetAddress address, int port) throws IOException;
    }

    public AuthenticatedPerfectLink(InetAddress dstAddress, int port, int dstPort, APLMessageListener listener, int senderId, int receiverId, PrivateKey myPrivKey, PublicKey dstPubKey) throws SocketException {
        this.listener = listener;
        this.senderId = senderId;
        this.receiverId = receiverId;
        this.dstPubKey = dstPubKey;
        this.stubbornLink = new StubbornLink(dstAddress, port, dstPort, this::receiveMessage);
        try {
            doHandshake(myPrivKey);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void doHandshake(PrivateKey myPrivKey) throws Exception {
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("DH");
        keyPairGenerator.initialize(2048);
        this.keyPair = keyPairGenerator.generateKeyPair();

        int s = sentSeqNum.incrementAndGet();
        APLMessageContent handshakeContent = new APLContent(keyPair.getPublic(), s);
        APLHandshakeMessage handshake = new APLHandshakeMessage(handshakeContent, myPrivKey);
        stubbornLink.sendMessage(handshake, s);
    }

    public synchronized <T extends Serializable> void send(T data) throws IOException {
        // System.out.println("[APL] Sending message: " + data.getClass().getSimpleName());
        if (secret == null) {
            System.out.println("[APL] Secret not established yet. Dropping message.");
            throw new ExceptionInInitializerError("Secret not established yet.");
        }
        int s = sentSeqNum.incrementAndGet();
        APLContent content = new APLContent(data, s);
        APLAuthedMessage message = new APLAuthedMessage(content, generateMAC(content));
        stubbornLink.sendMessage(message, s);
        // System.out.println("[APL] Message sent: " + data.getClass().getSimpleName() + " seqNum: " + s);
    }

    private void receiveMessage(Object message, InetAddress address, int port) throws Exception {
        // System.out.println("[APL] Received message from " + address + " port: " + port);
        switch (message) {
            case APLAuthedMessage authedMsg -> {
                if (!verifyMAC(authedMsg)) {
                    APLContent content = (APLContent) authedMsg.content;
                    System.out.println("[APL] APLAuthedMessage authentication failed. Dropping. \n Message: " + content.content.getClass().getSimpleName() + " address: " + address + " port: " + port);
                    return;
                }
    
                APLContent content = (APLContent) authedMsg.content;
                long msgSeqNum = content.seqNum;
    
                synchronized (this) {
                    // System.out.println("LOCKED RECEIVED SEQ NUM 1");
                    if (msgSeqNum <= receivedSeqNum.get()) {
                        System.out.println("[APL] Node " + senderId + " received Duplicate or already received message. Sending ACK and dropping. \n Message: " + content.content.getClass().getSimpleName() + " address: " + address + " port: " + port);
                        sendAck(msgSeqNum);
                        return;
                    }
    
                    if (msgSeqNum == receivedSeqNum.get() + 1) {
                        receivedSeqNum.incrementAndGet();
                    } else {
                        System.out.println("[APL] Out-of-order message received. Dropping." + 
                        "\n Expected: " + receivedSeqNum.get() + " received: " + msgSeqNum +
                        "\n from node: " + senderId + " address: " + address + " port: " + port + 
                        "\n Message: " + content.content.getClass().getSimpleName());
                        return;
                    }
                }
                sendAck(msgSeqNum);
                listener.receive(receiverId, content.content, address, port);
            }
            case APLAck ack -> {
    
                if (secret == null) {
                    System.out.println("[APL] Secret not established yet. Dropping ACK.");
                    return;
                }
    
                if (!verifyMAC(ack)) {
                    System.out.println("[APL] ACK authentication failed. Dropping.");
                    return;
                }
    
                synchronized (this) {
                    // System.out.println("LOCKED CONFIRMED SEQ NUM");
                    if (ack.seqNum == confirmedSeqNum.get() + 1) {
                        confirmedSeqNum.incrementAndGet();
                    } else {
                        System.out.println("[APL] Unexpected ACK received. Ignoring. Expected: " + confirmedSeqNum.get() + " received: " + ack.seqNum + " address: " + address + " port: " + port);
                        return;
                    }
                }
                stubbornLink.confirmAck(ack.seqNum);
            }
            case APLHandshakeMessage handshake -> {
                APLContent content = (APLContent) handshake.content;
                PublicKey pubKey = (PublicKey) content.content;
    
                if (!CryptoLib.verifySignature(handshake.content, handshake.signature, dstPubKey)) {
                    System.out.println("[APL] Handshake failed. Dropping.");
                    return;
                }
    
                synchronized (this) {
                    // System.out.println("LOCKED RECEIVED SEQ NUM 2");
                    if (content.seqNum == receivedSeqNum.get() + 1) {
                        secret = establishSharedSecret(this.keyPair.getPrivate(), pubKey);
                        receivedSeqNum.incrementAndGet();
                    } else {
                        if (secret != null) {
                            sendAck(content.seqNum);
                        }
                        System.out.println("[APL] Node = " + senderId + " received Handshake out-of-order. Dropping.");
                        return;
                    }
                }
                sendAck(content.seqNum);
            }
            case null, default -> System.out.println("[APL] Received unknown message type");
        }
    }


    private static SecretKeySpec establishSharedSecret(PrivateKey privateKey, PublicKey publicKey) throws Exception {
        KeyAgreement keyAgreement = KeyAgreement.getInstance("DH");
        keyAgreement.init(privateKey);
        keyAgreement.doPhase(publicKey, true);
        byte[] sharedSecret = keyAgreement.generateSecret();
        return new SecretKeySpec(sharedSecret, 0, 16, "AES");
    }

    private synchronized void sendAck(long seqNum) throws IOException {
        // System.out.println("[APL] Sending ACK for seqNum: " + seqNum + " to node " + receiverId);
        APLAck ack = new APLAck(seqNum, generateMAC(seqNum));
        stubbornLink.sendAck(ack);
    }

    private String generateMAC(Object data) {
        try {
            return CryptoLib.generateMAC(data, secret);
        } catch (Exception e) {
            e.printStackTrace();
            return "";
        }
    }

    private boolean verifyMAC(APLAuthedMessage msg) {
        String mac = generateMAC(msg.content);
        return msg.mac.equals(mac);
    }

    private boolean verifyMAC(APLAck ack) {
        return ack.mac.equals(generateMAC(ack.seqNum));
    }

    public void stop() {
        stubbornLink.stop();
    }

    private interface APLMessageContent extends Serializable { }

    private static class APLAck implements APLMessageContent {
        public long seqNum;
        public String mac;

        public APLAck(long seqNum, String mac) {
            this.seqNum = seqNum;
            this.mac = mac;
        }
    }

    private static class APLContent implements APLMessageContent {
        public Object content;
        public long seqNum;

        public APLContent(Object content, long seqNum) {
            this.content = content;
            this.seqNum = seqNum;
        }
    }

    private static class APLAuthedMessage implements Serializable {
        private APLMessageContent content;
        private String mac;

        public APLAuthedMessage(APLMessageContent content, String mac) {
            this.content = content;
            this.mac = mac;
        }

    }

    private static class APLHandshakeMessage implements Serializable {
        public APLMessageContent content;
        public String signature;

        public APLHandshakeMessage(APLMessageContent content, PrivateKey signKey) throws Exception {
            this.content = content;
            this.signature = CryptoLib.signMessage(content, signKey);
        }
    }

}
