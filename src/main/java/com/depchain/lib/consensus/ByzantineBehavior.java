package com.depchain.lib.consensus;
import com.depchain.lib.consensus.ByzantineReadWriteEpochConsensus.*;
import com.depchain.lib.crypto.CryptoLib;
import com.depchain.lib.util.Tuple;
import com.depchain.server.transactions.BatchInfo;
import com.depchain.server.transactions.Transaction;

import java.io.Serializable;
import java.security.PrivateKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
public class ByzantineBehavior {

    public static Tuple<Serializable, String> createFakeState(PrivateKey privKey, int totalNodes) {
        BatchInfo info = fakeBatchInfo(3);
        State state = new State(
            new Tuple<>(0, new Value(info, Collections.nCopies(3, 0), Collections.nCopies(3, "FAKESIGNATURE"))),
            new ArrayList<>(),
            totalNodes
        );

        try {
            String signature = CryptoLib.signMessage(state, privKey);
            return new Tuple<>(state, signature);
        } catch(Exception e) {
            System.out.println("Failed to fake state in byzentine behavior!");
        }
        return null;
    }

    public static BatchInfo fakeBatchInfo(int i) {
        BatchInfo batchInfo = new BatchInfo();
        List<Transaction> transactions = new ArrayList<>();
        for(int j = 0; j < i; j++) {
            transactions.add(new Transaction("FAKE", "FAKE"));
        }
        batchInfo.transactions = transactions;
        return batchInfo;
    }



}
