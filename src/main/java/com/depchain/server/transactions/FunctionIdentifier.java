package com.depchain.server.transactions;

public enum FunctionIdentifier {

    // ISTCoin funcion identifiers from EVM
    TRANSFER("TRANSFER", "a9059cbb"),
    TRANSFER_FROM("TRANSFER_FROM", "23b872dd"),
    BALANCE_OF("BALANCE_OF", "70a08231"),
    APPROVE("APPROVE", "095ea7b3"),
    ALLOWANCE("ALLOWANCE", "dd62ed3e"),
    
    // Blacklist
    ADDBLACKLIST("ADD", "44337ea1"),
    REMOVEBLACKLIST("REMOVE", "537df3b6"),
    ISBLACKLISTED("IS_BLACKLISTED", "fe575a87");

    private final String name;
    private final String code;

    FunctionIdentifier(String name, String code) {
        this.name = name;
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public String getCode() {
        return code;
    }

    public static String codeFromName(String name) {
        for (FunctionIdentifier functionIdentifier : FunctionIdentifier.values()) {
            if (functionIdentifier.getName().equals(name)) {
                return functionIdentifier.getCode();
            }
        }
        return null;
    }
    
}
