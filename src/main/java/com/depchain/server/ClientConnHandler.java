package com.depchain.server;

import com.depchain.lib.network.MultiplexFairLossLink;
import com.depchain.lib.network.PerfectLink;

import java.net.InetAddress;
import java.net.SocketException;

public class ClientConnHandler {

    private MultiplexFairLossLink fllLink;
    private final int port;
    private final OnNewConnectionListener onNewConnectionListener;
    private final OnReceiveListener onReceiveListener;

    int connecionId = 0;

    public interface OnNewConnectionListener {
        void onNewConnection(int connectionId, PerfectLink link);
    }

    public interface OnReceiveListener {
        void onReceive(int channelId, Object message, InetAddress address, int port);
    }

    public ClientConnHandler(int port, OnNewConnectionListener onNewConnectionListener, OnReceiveListener onReceiveListener) {
        this.port = port;
        this.onNewConnectionListener = onNewConnectionListener;
        this.onReceiveListener = onReceiveListener;
        try {
            fllLink = MultiplexFairLossLink.getInstance(port + 999);
            fllLink.setUndirectedListener(this::onReceive);
        } catch (SocketException e) {
            System.out.println("Error creating multiplex fair loss link");
            e.printStackTrace();
        }
    }

    public void onReceive(Object message, InetAddress address, int port) throws SocketException {
        System.out.println("Received message from " + address + ":" + port);
        PerfectLink link = new PerfectLink(connecionId, address, this.port + 999, port, onReceiveListener::onReceive, null);
        onNewConnectionListener.onNewConnection(connecionId, link);
        connecionId++;
    }
}