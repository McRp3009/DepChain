package com.depchain.lib.network;

import java.io.IOException;
import java.io.Serializable;
import java.net.InetAddress;
import java.net.SocketException;
import java.security.*;
import java.util.concurrent.atomic.AtomicInteger;


public class PerfectLink {

    private final PLMessageListener listener;
    private final StubbornLink stubbornLink;

    private int receiverId;

    private int sentSeqNum = 0;
    private int confirmedSeqNum = 0;
    private final AtomicInteger receivedSeqNum = new AtomicInteger(0);

    private final PublicKey dstPubKey;

    public void setReceiverId(int clientId) {
        this.receiverId = clientId;
    }

    public interface PLMessageListener {
        void receive(int channelId, Object message, InetAddress address, int port) throws IOException;
    }

    public PerfectLink(int receiverId, InetAddress dstAddress, int port, int dstPort, PLMessageListener listener, PublicKey dstPubKey) throws SocketException {
        this.listener = listener;
        this.dstPubKey = dstPubKey;
        this.receiverId = receiverId;
        this.stubbornLink = new StubbornLink(dstAddress, port, dstPort, this::receiveMessage);
    }

    public synchronized <T extends Serializable> void send(T data) throws IOException {
        sentSeqNum++;
        PLMessage message = new PLMessage(data, sentSeqNum);
        stubbornLink.sendMessage(message, sentSeqNum);
    }

    private void receiveMessage(Object message, InetAddress address, int port) throws Exception {
        switch (message) {
            case PLMessage msg -> {
                Object content = msg.content;
                long msgSeqNum = msg.seqNum;

                synchronized(this) {

                    if (msgSeqNum <= receivedSeqNum.get()) {
                        // Duplicate or out-of-order message
                        // System.out.println("[PL] Duplicate or already received message. Sending ACK and dropping.");
                        sendAck(msgSeqNum);
                        return;
                    }
    
                    if (msgSeqNum == receivedSeqNum.get() + 1) {
                        // In-order message, process it
                        receivedSeqNum.set((int) msgSeqNum);
                        sendAck(msgSeqNum);
                        listener.receive(receiverId, content, address, port);
                    } else {
                        // Out-of-order message (higher sequence number than expected)
                        // System.out.println("[PL] Out-of-order message received. Dropping.");
                    }

                }
            }
            case PLAck ack -> {

                synchronized(this) {
                    if (ack.seqNum == confirmedSeqNum + 1) {
                        confirmedSeqNum = (int) ack.seqNum;
                        stubbornLink.confirmAck(ack.seqNum);
                    } else {
                        // System.out.println("[PL] Unexpected ACK received. Ignoring.");
                    }
                }
            }
            case null, default -> System.out.println("[PL] Received unknown message type");
        }
    }

    private synchronized void sendAck(long seqNum) throws IOException {
        PLAck ack = new PLAck(seqNum);
        stubbornLink.sendAck(ack);
    }

    public void stop() {
        stubbornLink.stop();
    }

    private static class PLAck implements Serializable {
        public long seqNum;
        public PLAck(long seqNum) {
            this.seqNum = seqNum;
        }
    }

    private static class PLMessage implements Serializable {
        public Object content;
        public long seqNum;
        public PLMessage(Object content, long seqNum) {
            this.content = content;
            this.seqNum = seqNum;
        }
    }

}
