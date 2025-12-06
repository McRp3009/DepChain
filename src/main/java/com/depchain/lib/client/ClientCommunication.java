package com.depchain.lib.client;

import com.depchain.lib.crypto.CryptoLib;

import java.io.Serializable;
import java.security.PrivateKey;
import java.time.Instant;

public class ClientCommunication {
    public static class ClientMessage implements Serializable {
        public String type;
        public Object content;
        public int requestId;
        public String address; // identifier since every client has a unique address

        public ClientMessage(String type, Object content, int requestId, String address) {
            this.requestId = requestId;
            this.type = type;
            this.content = content;
            this.address = address;
        }

    }

    public static class SignedClientMessage extends ClientMessage {
        public String signature;

        public SignedClientMessage(String type, Object content, int requestId, String address, PrivateKey privateKey) {
            super(type, content, requestId, address);
            try {
                if(content == null || privateKey == null) {
                    this.signature = "";
                } else {
                    this.signature = CryptoLib.signMessage(this.content.toString() + requestId, privateKey);
                }
            } catch (Exception ignored) {
            }

        }
        @Override
        public String toString() {
            return "SignedClientMessage{" +
                    "type='" + type + '\'' +
                    ", content=" + content +
                    ", requestId=" + requestId +
                    ", address='" + address + '\'' +
                    ", signature='" + signature + '\'' +
                    '}';
        }
    }
}
