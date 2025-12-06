package com.depchain.server.transactions;

import java.io.Serializable;
import java.util.List;

public class BatchInfo implements Serializable {

    public List<Transaction> transactions;

    @Override
    public String toString() {
        return "BatchInfo{" +
                "transactions=" + transactions +
                '}';
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) {
            return true;
        }
        if (obj == null || obj.getClass() != this.getClass()) {
            return false;
        }
        BatchInfo batchInfo = (BatchInfo) obj;
        return batchInfo.transactions.equals(this.transactions);
    }

    @Override
    public int hashCode() {
        int hashCode = 0;
        for (Transaction transaction : transactions) {
            hashCode += transaction.hashCode();
        }
        return hashCode;
    }

}
