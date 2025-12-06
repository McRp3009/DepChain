package com.depchain.lib.network;

import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class MultiplexFairLossLink {

    private static final Map<Integer, MultiplexFairLossLink> instances = new HashMap<>();

    private static final int MAX_PACKET_SIZE = 1472;

    // Listening socket for packets
    private final DatagramSocket socket;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private volatile boolean running = true;

    private final AtomicInteger idNum = new AtomicInteger(0);

    // Routing table for the connections <connectionId, dstSocket>
    private final Map<Integer, InetSocketAddress> routingTable = new HashMap<>();

    private final Map<InetSocketAddress, FLLMessageListener> handlers = new HashMap<>();

    private FLLUndirectedMessageListener undirectedListener;

    public interface FLLMessageListener {
        void receive(Object message, InetAddress address, int port) throws Exception;
    }

    /**
     * Interface for the event listener for the undirected messages
     */
    public interface FLLUndirectedMessageListener {
        void receive(Object message, InetAddress address, int port) throws Exception;
    }

    /**
     * Create a new Fair loss link, opens a socket for sending and
     * receiving packets
     * @param port the port to be used to send and receive packets
     * @throws SocketException if failed to open the socket
     */
    public MultiplexFairLossLink(int port) throws SocketException {
        this.socket = new DatagramSocket(port);
        this.undirectedListener = null;
        startReceiver();
    }

    public static synchronized MultiplexFairLossLink getInstance(int port) throws SocketException {
        return instances.computeIfAbsent(port, p -> {
            try {
                return new MultiplexFairLossLink(p);
            } catch (SocketException e) {
                System.out.println(" >>> " + e.getMessage() + " >>> " + port);
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * Set the event listener for all undirected messages
     * @param listener listener for the undirected messages
     */
    public void setUndirectedListener(FLLUndirectedMessageListener listener) {
        this.undirectedListener = listener;
    }

    /**
     * Inform the link that a new connection is being added, therefore
     * this link will be added to the routing table
     * @param dstAddress the destination IP address
     * @param dstPort the destination port
     * @param listener the event listener for the new connection
     * @return the identifier of the new connection, if the connection
     *      already exists, the existing identifier will be returned.
     *      Similar to a file descriptor, this identifier will be used
     *      to send messages and to identify the connection
     */
    public int addConnection(InetAddress dstAddress, int dstPort, FLLMessageListener listener) {
        Objects.requireNonNull(dstAddress);
        Objects.requireNonNull(listener);
        InetSocketAddress address = new InetSocketAddress(dstAddress, dstPort);
        // find if there is an existing connection to the same address
        for (Map.Entry<Integer, InetSocketAddress> entry : routingTable.entrySet()) {
            if (entry.getValue().equals(address)) {
                return entry.getKey();
            }
        }
        // Create a new connection
        int connectionId = idNum.getAndIncrement();
        routingTable.put(connectionId, address);
        handlers.put(address, listener);
        return connectionId;
    }

    /**
     * Send a message to the destination identified by the connectionId
     * @param data the message to be sent
     * @param connectionId the identifier of the connection
     * @param <T> the type of the message, must be serializable
     */
    public <T extends Serializable> void send(T data, int connectionId) throws IOException {
        Objects.requireNonNull(data);
        InetSocketAddress dstSocket = routingTable.get(connectionId);
        if (dstSocket == null)
            throw new IllegalArgumentException("ConnectionId invalid");

        byte[][] divided_msg = objectToByteArrays(data);

        // Send the size of the buffer first
        byte[] filipe = ByteBuffer.allocate(4).putInt(divided_msg.length).array();
        DatagramPacket sizePacket = new DatagramPacket(
                filipe,
                Integer.BYTES,
                dstSocket
        );
        socket.send(sizePacket);

        // Send each part of the divided message
        for (byte[] daniel : divided_msg) {
            DatagramPacket packet = new DatagramPacket(
                    daniel,
                    daniel.length,
                    dstSocket
            );
            socket.send(packet);
        }
        // System.out.println("[FLL] MESSAGE SENT TO " + dstSocket.getAddress() + ":" + dstSocket.getPort());
    }

    /**
     * Close a connection identified by the connectionId
     * @param connectionId the identifier of the connection
     */
    public void closeConnection(int connectionId) {
        InetSocketAddress dstSocket = routingTable.remove(connectionId);
        if (dstSocket != null) {
            handlers.remove(dstSocket);
        }
    }

    /**
     * Shutdown the link, stop receiving packets and close the socket
     */
    public void stop() {
        running = false;
        executor.shutdown();
        socket.close();
    }

    private byte[][] objectToByteArrays(Serializable data) throws IOException {
        // Convert message to byte array
        ByteArrayOutputStream byteStream = new ByteArrayOutputStream();
        ObjectOutputStream objectStream = new ObjectOutputStream(byteStream);
        objectStream.writeObject(data);
        objectStream.flush();
        byte[] buffer = byteStream.toByteArray();

        int msg_size = buffer.length;
        int n_chunks = msg_size / MAX_PACKET_SIZE + 1;
        byte[][] divided_msg = new byte[n_chunks][];

        // Divide the message into chunks of the same size
        for (int i = 0; i < n_chunks; i++) {
            int start = i * MAX_PACKET_SIZE;
            int end = Math.min(start + MAX_PACKET_SIZE, buffer.length);
            divided_msg[i] = Arrays.copyOfRange(buffer, start, end);
        }
        return divided_msg;
    }

    private void startReceiver() {
        executor.submit(() -> {
            try {
                while (running) {
                    receivePacket();
                }
            } catch (Exception e) {
                System.out.println(e.getMessage());
            }
        });
    }

    private void receivePacket() throws Exception {
        byte[] sizeBuffer = new byte[Integer.BYTES];

        DatagramPacket sizePacket = new DatagramPacket(sizeBuffer, sizeBuffer.length);
        socket.receive(sizePacket);

        int n_chunks = ByteBuffer.wrap(sizePacket.getData()).getInt();
        InetAddress address = sizePacket.getAddress();
        int port = sizePacket.getPort();
        if (n_chunks <= 0)
            return;

        // Allocate buffer for divided message
        byte[][] divided_msg = new byte[n_chunks][MAX_PACKET_SIZE];

        // Receive each part of the divided message
        for (int i = 0; i < n_chunks; i++) {
            DatagramPacket packet = new DatagramPacket(divided_msg[i], MAX_PACKET_SIZE);
            socket.receive(packet);
            // If the packet is not from the same address and port, ignore it
            if (!packet.getAddress().equals(address) || packet.getPort() != port)
                continue;
            divided_msg[i] = packet.getData();
        }

        // Reassemble the full message
        byte[] message = new byte[n_chunks * MAX_PACKET_SIZE];
        for (int i = 0; i < n_chunks; i++) {
            System.arraycopy(divided_msg[i], 0, message, i * MAX_PACKET_SIZE, divided_msg[i].length);
        }

        // Convert back into object
        Object data;
        try {
            ByteArrayInputStream byteStream = new ByteArrayInputStream(message);
            ObjectInputStream objectStream = new ObjectInputStream(byteStream);
            data = objectStream.readObject();
        } catch (Exception e) {
            // System.out.println(" >>>>> " + e.getMessage());
            return;
        }

        FLLMessageListener listener = handlers.get(new InetSocketAddress(address, port));
        if (listener != null)
            new Thread(() -> {
                try {
                    // System.out.println("[FLL] RECEIVED MESSAGE FROM " + address + ":" + port);
                    listener.receive(data, address, port);
                } catch (Exception e) {
                    System.out.println(e.getMessage());
                }
            }).start();
        else {
            // System.out.println("[FLL1] RECEIVED UNDIRECTED MESSAGE FROM " + address + ":" + port);
            if (undirectedListener != null)
                new Thread(() -> {
                    try {
                        // System.out.println("[FLL2] RECEIVED UNDIRECTED MESSAGE FROM " + address + ":" + port);
                        undirectedListener.receive(data, address, port);
                    } catch (Exception e) {
                        System.out.println(e.getMessage());
                    }
                    FLLMessageListener l= handlers.get(new InetSocketAddress(address, port));
                    if (l != null)
                        new Thread(() -> {
                            try {
                                l.receive(data, address, port);
                            } catch (Exception e) {
                                System.out.println(e.getMessage());
                            }
                        }).start();
                }).start();
        }
    }
}
