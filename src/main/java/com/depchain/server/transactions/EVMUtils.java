package com.depchain.server.transactions;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class EVMUtils {

    public static Object extractResult(ByteArrayOutputStream byteArrayOutputStream, String resultType) throws TransactionException {
        String[] lines = byteArrayOutputStream.toString().split("\\r?\\n");
        System.out.println("\n\n\n" + lines[lines.length-1] + "\n\n\n");
        JsonObject jsonObject = JsonParser.parseString(lines[lines.length - 1]).getAsJsonObject();
        String result = jsonObject.get("opName").getAsString();
        if (result.equals("REVERT")) {
            throw new TransactionException(extractRevertReason(jsonObject));
        }

        switch (resultType) {
            case "ADDRESS" -> {
                return extractAddressFromReturnData(jsonObject);
            }
            case "LONG" -> {
                return extractLongFromReturnData(jsonObject);
            }
            case "BOOLEAN" -> {
                return extractBooleanFromReturnData(jsonObject);
            }
            default -> {
                throw new IllegalStateException("Unexpected value: " + resultType);
            }
        }


    }

    private static String extractRevertReason(JsonObject jsonObject) {
        String error = jsonObject.get("error").getAsString();
        String code = error.substring(2, 10);
        System.out.println("Code: " + code);
        if (code.equals("08c379a0")) {
            try {
                int size = Integer.parseInt(error.substring(74, 138), 16);
                int stringStart = 138;
                if (error.length() < stringStart + (size * 2)) {
                    return "Error data too short";
                }
                String reason = error.substring(stringStart, stringStart + size * 2);
                StringBuilder revertReason = new StringBuilder();
                for (int i = 0; i < reason.length(); i += 2) {
                    revertReason.append((char) Integer.parseInt(reason.substring(i, i + 2), 16));
                }
                return revertReason.toString();
            } catch (Exception e) {
                return "Error parsing revert reason: " + e.getMessage();
            }
        }
        return ErrorIdentifier.descriptionFromCode(code);
    }

    public static String extractAddressFromReturnData(JsonObject jsonObject) {
        String memory = jsonObject.get("memory").getAsString();
        JsonArray stack = jsonObject.get("stack").getAsJsonArray();
        int offset = Integer.decode(stack.get(stack.size() - 1).getAsString());
        int size = Integer.decode(stack.get(stack.size() - 2).getAsString());
        String returnData = memory.substring(2 + offset * 2, 2 + offset * 2 + size * 2);

        if (returnData.length() < 40) {
            return "Invalid Address - Too short!";
        }

        // Extrair os últimos 40 caracteres (20 bytes) do returnData
        String addressHex = returnData.substring(returnData.length() - 40);
        return "0x" + addressHex;
    }

    public static Long extractLongFromReturnData(JsonObject jsonObject) {
        String memory = jsonObject.get("memory").getAsString();
        JsonArray stack = jsonObject.get("stack").getAsJsonArray();
        int offset = Integer.decode(stack.get(stack.size() - 1).getAsString());
        int size = Integer.decode(stack.get(stack.size() - 2).getAsString());
        String returnData = memory.substring(2 + offset * 2, 2 + offset * 2 + size * 2);
        return Long.parseLong(returnData, 16);
    }

    public static boolean extractBooleanFromReturnData(JsonObject jsonObject) {
        String memory = jsonObject.get("memory").getAsString();
        JsonArray stack = jsonObject.get("stack").getAsJsonArray();
        int offset = Integer.decode(stack.get(stack.size() - 1).getAsString());
        int size = Integer.decode(stack.get(stack.size() - 2).getAsString());
        String returnData = memory.substring(2 + offset * 2, 2 + offset * 2 + size * 2);
        return new BigInteger(returnData, 32).equals(BigInteger.ONE);
    }

    public static String padHexStringTo256Bit(String hexString) {
        if (hexString.startsWith("0x")) {
            hexString = hexString.substring(2);
        }

        int length = hexString.length();
        int targetLength = 64;

        if (length >= targetLength) {
            return hexString.substring(0, targetLength);
        }

        return "0".repeat(targetLength - length) +
                hexString;
    }    
    
}
