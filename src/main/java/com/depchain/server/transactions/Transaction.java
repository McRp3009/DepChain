package com.depchain.server.transactions;

import java.io.Serializable;

import org.hyperledger.besu.datatypes.Address;
import org.json.JSONObject;

public class Transaction implements Serializable {

    public String senderAddress;
    public String data;


    public Transaction(String address, String data) {
        this.senderAddress = address;
        this.data = data;
    }

    public JSONObject toJsonObject() {
        JSONObject jsonObject = new JSONObject();
        jsonObject.put("senderAddress", senderAddress);
        jsonObject.put("data", data);
        return jsonObject;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) {
            return true;
        }
        if (obj == null || obj.getClass() != this.getClass()) {
            return false;
        }
        Transaction transaction = (Transaction) obj;
        return transaction.senderAddress.equals(this.senderAddress) && transaction.data.equals(this.data);
    }

    @Override
    public int hashCode() {
        return this.senderAddress.hashCode() + this.data.hashCode();
    }

    @Override 
    public String toString() {
        return "Transaction{" +
                "senderAddress='" + senderAddress + '\'' +
                ", data=" + data +
                '}';
    }

    public Transaction(JSONObject transactionObject) {
        this.senderAddress = transactionObject.getString("senderAddress");
        this.data = transactionObject.getString("data");
    }

}