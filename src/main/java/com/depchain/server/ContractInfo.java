package com.depchain.server;

import org.hyperledger.besu.datatypes.Address;

public class ContractInfo {

    private final String ACCOUNT_TYPE = "SMART_CONTRACT";
    public String name;
    public Address address;
    public String deployCode;
    public String runtimeCode;
    public Address ownerAddress;
        
}
