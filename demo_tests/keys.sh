#!/bin/bash

# Set the directory to store keys
KEY_DIR="blockchain_keys"

if [ -d "$KEY_DIR" ]; then
    rm -rf "$KEY_DIR"
fi

mkdir -p "$KEY_DIR"

# Generate 10 key pairs
for i in {0..9}; do
    PRIVATE_KEY="$KEY_DIR/node_${i}_private"
    PUBLIC_KEY="$KEY_DIR/node_${i}_public"

    echo "Generating key pair $i..."

    # Generate private key in PKCS#8 DER format for Java
    openssl genpkey -algorithm RSA -out "${PRIVATE_KEY}.pem" -pkeyopt rsa_keygen_bits:2048
    openssl pkcs8 -topk8 -nocrypt -in "${PRIVATE_KEY}.pem" -outform DER -out "${PRIVATE_KEY}.der"
    rm "${PRIVATE_KEY}.pem"

    # Extract public key in X.509 DER format
    openssl rsa -pubout -in "${PRIVATE_KEY}.der" -outform DER -out "${PUBLIC_KEY}.der"
done

# Generate client key pair
CLIENT_PRIVATE_KEY="$KEY_DIR/client_private"
CLIENT_PUBLIC_KEY="$KEY_DIR/client_public"

echo "Generating client key pair..."

# Generate private key in PKCS#8 DER format for Java
openssl genpkey -algorithm RSA -out "${CLIENT_PRIVATE_KEY}.pem" -pkeyopt rsa_keygen_bits:2048
openssl pkcs8 -topk8 -nocrypt -in "${CLIENT_PRIVATE_KEY}.pem" -outform DER -out "${CLIENT_PRIVATE_KEY}.der"
rm "${CLIENT_PRIVATE_KEY}.pem"

# Extract public key in X.509 DER format
openssl rsa -pubout -in "${CLIENT_PRIVATE_KEY}.der" -outform DER -out "${CLIENT_PUBLIC_KEY}.der"

echo "Key pair generation complete. Keys stored in $KEY_DIR"