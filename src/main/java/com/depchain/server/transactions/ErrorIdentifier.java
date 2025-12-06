package com.depchain.server.transactions;

public enum ErrorIdentifier {

    ERC20InsufficientBalance("e450d38c", "Insufficient Balance to perform this transfer"),
    ERC20InsufficientAllowance("fb8f41b2", "Insufficient Allowance to perform this transfer");

    private final String code;
    private final String description;

    ErrorIdentifier(String code, String description) {
        this.code = code;
        this.description = description;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return description;
    }

    public static String descriptionFromCode(String code) {
        for (ErrorIdentifier errorIdentifier : ErrorIdentifier.values()) {
            if (errorIdentifier.getCode().equals(code)) {
                return errorIdentifier.getName();
            }
        }
        return null;
    }

}
