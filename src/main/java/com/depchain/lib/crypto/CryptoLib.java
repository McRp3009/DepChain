package com.depchain.lib.crypto;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.io.ObjectOutputStream;
import java.security.*;
import java.util.Arrays;
import java.util.Base64;

public class CryptoLib {

    public static String generateMAC(Object message, SecretKeySpec secret) throws Exception {
        byte[] messageBytes;
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ObjectOutputStream oos = new ObjectOutputStream(baos)) {
            oos.writeObject(message);
            messageBytes = baos.toByteArray();
        }
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(secret);
        byte[] macBytes = mac.doFinal(messageBytes);
        return Base64.getEncoder().encodeToString(macBytes);
    }

    public static String signMessage(Object message, PrivateKey privateKey) throws Exception {
        byte[] messageBytes;
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ObjectOutputStream oos = new ObjectOutputStream(baos)) {
            oos.writeObject(message);
            messageBytes = baos.toByteArray();
        }
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(privateKey);
        signature.update(messageBytes);
        return Base64.getEncoder().encodeToString(signature.sign());
    }

    public static boolean verifySignature(Object message, String signatureStr, PublicKey publicKey) throws Exception {
        byte[] messageBytes;
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ObjectOutputStream oos = new ObjectOutputStream(baos)) {
            oos.writeObject(message);
            messageBytes = baos.toByteArray();
        }
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initVerify(publicKey);
        signature.update(messageBytes);
        byte[] signatureBytes = Base64.getDecoder().decode(signatureStr);
        return signature.verify(signatureBytes);
    }

    public static String generateAddressHash(PublicKey publicKey) throws NoSuchAlgorithmException {
        // Get the encoded public key bytes
        byte[] publicKeyBytes = publicKey.getEncoded();

        // Hash the public key using SHA-256
        MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
        byte[] hash = sha256.digest(publicKeyBytes);

        // Take the last 20 bytes of the hash
        byte[] addressBytes = Arrays.copyOfRange(hash, hash.length - 20, hash.length);

        // Convert to hexadecimal string
        StringBuilder hexAddress = new StringBuilder();
        for (byte b : addressBytes) {
            hexAddress.append(String.format("%02x", b));
        }
        return hexAddress.toString();
    }
}

