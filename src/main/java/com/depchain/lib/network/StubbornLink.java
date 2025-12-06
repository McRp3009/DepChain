package com.depchain.lib.network;

import java.io.IOException;
import java.io.Serializable;
import java.net.InetAddress;
import java.net.SocketException;
import java.util.Map;
import java.util.concurrent.*;

public class StubbornLink {

    private static final int TIMEOUT = 5000;
    private final Map<Long, ScheduledFuture<?>> timers = new ConcurrentHashMap<>();
    private final SBLMessageListener listener;
    private final MultiplexFairLossLink fairLossLink;
    private final int fllConnectionId;
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);

    public interface SBLMessageListener {
        void receive(Object message, InetAddress address, int port) throws Exception;
    }

    public StubbornLink(InetAddress dstAddress, int port, int dstPort, SBLMessageListener listener) throws SocketException {
        this.listener = listener;
        this.fairLossLink = MultiplexFairLossLink.getInstance(port);
        this.fllConnectionId = fairLossLink.addConnection(dstAddress, dstPort, this::receiveMessage);
    }

    public <T extends Serializable> void sendMessage(T data, long seqNum) throws IOException {
        SBLPacket message = new SBLPacket(data);
        send(message);
        scheduleRetransmission(message, seqNum);
    }

    public <T extends Serializable> void sendAck(T data) throws IOException {
        send(new SBLPacket(data));
    }

    private void send(SBLPacket p) throws IOException {
        fairLossLink.send(p, fllConnectionId);
    }

    private void scheduleRetransmission(SBLPacket message, long seqNum) {
        Runnable retransmit = new Runnable() {
            @Override
            public void run() {
                if (!timers.containsKey(seqNum)) return;
                try {
                    fairLossLink.send(message, fllConnectionId);
                    ScheduledFuture<?> timer = scheduler.schedule(this, TIMEOUT, TimeUnit.MILLISECONDS);
                    timers.put(seqNum, timer);
                } catch (IOException e) {
                    System.out.println(e.getMessage());
                }
            }
        };
        ScheduledFuture<?> timer = scheduler.schedule(retransmit, TIMEOUT, TimeUnit.MILLISECONDS);
        timers.put(seqNum, timer);
    }

    public void confirmAck(long seqNum) {
        if (timers.containsKey(seqNum)) {
            timers.remove(seqNum).cancel(false);
        }
    }

    private void receiveMessage(Object message, InetAddress address, int port) throws Exception {
        if(message instanceof SBLPacket msg) {
            listener.receive(msg.content, address, port);
        } else {
            System.out.println("Received unknown message type");
        }
    }

    public void stop() {
        scheduler.shutdown();
        fairLossLink.closeConnection(fllConnectionId);
    }

    private static class SBLPacket implements Serializable {
        public Object content;
        public SBLPacket(Object content) {
            this.content = content;
        }
    }
    
}
