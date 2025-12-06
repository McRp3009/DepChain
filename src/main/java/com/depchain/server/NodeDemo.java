package com.depchain.server;

import com.depchain.lib.ClientInfo;
import com.depchain.lib.DataContainer;
import com.depchain.lib.consensus.ConsensusNetwork;
import com.depchain.lib.network.AuthenticatedPerfectLink;
import com.depchain.lib.util.Tuple;
import com.depchain.server.blockchain.BlockchainNode;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

public class NodeDemo {

    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            System.err.println("Usage: java NodeDemo <path to config1.json> <nodeId>");
            System.exit(1);
        }

        String configPath = args[0];
        int nodeId = Integer.parseInt(args[1]);

        String content = null;
        try {
            content = new String(Files.readAllBytes(Paths.get(configPath)));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        JSONObject config = new JSONObject(content);

        try {

            BlockchainNode node = createNode(config, nodeId);
            Thread.sleep(5000);
            userInteraction(node);

        } catch (Exception e) {
            e.printStackTrace();
        }

    }

    public static BlockchainNode createNode(JSONObject config, int nodeId) throws Exception {
        DataContainer container = DataContainer.getInstance();
        initContainer(config, nodeId, container);

        List<AuthenticatedPerfectLink> links = new ArrayList<>();
        ConsensusNetwork network = new ConsensusNetwork(container, links);
        initNetwork(nodeId, container, network);

        BlockchainNode blockchainNode = new BlockchainNode(container, network);

        return blockchainNode;

    }

    private static void initNetwork(int nodeId, DataContainer container, ConsensusNetwork network) throws IOException {
        int myPort = container.socketAddresses.get(nodeId).y;
        for(int i = 0; i < container.totalNodes; i++) {
            InetAddress address = InetAddress.getByName(container.socketAddresses.get(i).x);
            int port = container.socketAddresses.get(i).y;
            if(i != nodeId) {
                AuthenticatedPerfectLink l = createNodeToOther(nodeId, i, myPort, port, address, container.privateKey, container.publicKeys.get(i), network);
                network.addLink(l);
            } else {
                AuthenticatedPerfectLink l = createNodeToSelf(nodeId, myPort, address, container.privateKey, container.publicKeys.get(i), network);
                network.addLink(l);
            }
        }

    }

    private static void initContainer(JSONObject config, int nodeId, DataContainer container) throws Exception {
        JSONArray nodes = config.getJSONArray("nodes");
        JSONObject node = nodes.getJSONObject(nodeId);
        List<PublicKey> publicKeys = new ArrayList<>();
        List<Tuple<String, Integer>> socketAddresses = new ArrayList<>();
        container.nodeId = nodeId;
        container.totalNodes = nodes.length();
        container.faultyNodes = (nodes.length() - 1) / 3;
        container.leaderId = 0;
        container.amILeader = nodeId == 0;
        container.behaviour = node.getString("behaviour");
        String keyDir = node.getString("keys");
        String privKeyPath = keyDir + File.separator + "node_"  + nodeId  + "_private.der";
        container.privateKey = loadPrivateKey(privKeyPath);

        for(int i = 0; i < nodes.length(); i++) {
            JSONObject n = nodes.getJSONObject(i);
            String pubKeyPath = keyDir + File.separator + "node_" + i + "_public.der";
            PublicKey publicKey = loadPublicKey(pubKeyPath);
            publicKeys.add(publicKey);
            socketAddresses.add(new Tuple<>(n.getString("address"), n.getInt("port")));
        }
        container.publicKeys = publicKeys;
        container.socketAddresses = socketAddresses;

        JSONArray clients = config.getJSONArray("clients");
        Map<String, ClientInfo> clientInfos = new HashMap<>();
        for(int i = 0; i < clients.length(); i++) {
            JSONObject c = clients.getJSONObject(i);
            String name = c.getString("name");
            String clientKeyDir = c.getString("keys");
            ClientInfo clientInfo = new ClientInfo();
            clientInfo.address = c.getString("account_address");
            clientInfo.publicKey = loadPublicKey(clientKeyDir + File.separator + name + "_public.der");
            clientInfos.put(clientInfo.address, clientInfo);
        }

        container.clientInfos = clientInfos;

    }

    private static void userInteraction(BlockchainNode blockchainNode) {
        Scanner scanner = new Scanner(System.in);
        while (true) {
            String[] input = scanner.nextLine().split(" ");
            if (input.length == 0) {
                continue;
            }
            switch (input[0]) {
                case "v":
                case "view":
                    blockchainNode.viewBlockchain();
                    break;
                case "e":
                case "exit":
                    scanner.close();
                    return;
                default:
                    System.out.println("Unknown command: " + input[0]);
            }
        }
    }

    private static AuthenticatedPerfectLink createNodeToOther(int myId, int otherId, int myPort, int otherPort, InetAddress otherAddress, PrivateKey privateKey, PublicKey publicKey, ConsensusNetwork network) throws IOException {
        System.out.println("Creating link using " + myPort + " and " + otherId + " and " + 1);
        AuthenticatedPerfectLink myself_other = new AuthenticatedPerfectLink(
                otherAddress,
                myPort + otherId + 1, //socket
                otherPort + myId + 1, // who is talking to me
                network::onReceive,
                myId,
                otherId,
                privateKey,
                publicKey
        );

        return myself_other;

    }

    private static AuthenticatedPerfectLink createNodeToSelf(int nodeId, int port, InetAddress address, PrivateKey privateKey, PublicKey publicKey, ConsensusNetwork network) throws IOException {

        AuthenticatedPerfectLink myself_myself = new AuthenticatedPerfectLink(
                address,
                port,
                port,
                network::onReceive,
                nodeId,
                nodeId,
                privateKey,
                publicKey
        );

        return myself_myself;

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

}
