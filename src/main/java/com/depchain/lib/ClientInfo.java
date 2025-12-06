package com.depchain.lib;

import java.security.PublicKey;
import java.util.ArrayList;
import java.util.List;

import org.hyperledger.besu.datatypes.Address;

import com.depchain.lib.client.ClientCommunication.SignedClientMessage;
import com.depchain.lib.network.PerfectLink;

public class ClientInfo {
    public Address worldAddress;
    public String address;
    public PublicKey publicKey;
    public PerfectLink link;
    public int receivedReqId = 0;
    public final List<SignedClientMessage> receivedReq = new ArrayList<>();
    public long balance = 0;

    @Override
    public String toString() {
        return "ClientInfo{" +
                "address='" + address + '\'' +
                ", publicKey=" + publicKey +
                ", link=" + link +
                ", receivedReqId=" + receivedReqId +
                ", receivedReq=" + receivedReq +
                '}';
    }

    public String toJson() {
        String json = "{";
        json += "\"account_type\": \"EOA\",";
        json += "\"address\": \"" + address + "\",";
        json += "\"balance\": \"" + balance + "\"";
        json += "}";
        return json;
    }

}