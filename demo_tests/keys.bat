@echo off
setlocal enabledelayedexpansion

:: Set the directory to store keys
set KEY_DIR=blockchain_keys

if exist %KEY_DIR% (
    rmdir /s /q %KEY_DIR%
)

if not exist %KEY_DIR% mkdir %KEY_DIR%

:: Generate 10 node key pairs
for /L %%i in (0,1,3) do (
    set PRIVATE_KEY=%KEY_DIR%\node_%%i_private
    set PUBLIC_KEY=%KEY_DIR%\node_%%i_public

    echo Generating key pair for node %%i...

    :: Generate private key in PKCS#8 DER format for Java
    openssl genpkey -algorithm RSA -out "!PRIVATE_KEY!.pem" -pkeyopt rsa_keygen_bits:2048
    openssl pkcs8 -topk8 -nocrypt -in "!PRIVATE_KEY!.pem" -outform DER -out "!PRIVATE_KEY!.der"
    del "!PRIVATE_KEY!.pem"

    :: Extract public key in X.509 DER format
    openssl rsa -pubout -in "!PRIVATE_KEY!.der" -outform DER -out "!PUBLIC_KEY!.der"
)

:: Array of client names
set CLIENT_NAMES=Alice Bob Charlie

:: Generate client key pairs for each name in the array
for %%A in (%CLIENT_NAMES%) do (
    set CLIENT_PRIVATE_KEY=%KEY_DIR%\%%A_private
    set CLIENT_PUBLIC_KEY=%KEY_DIR%\%%A_public

    echo Generating key pair for client %%A...

    :: Generate private key in PKCS#8 DER format for Java
    openssl genpkey -algorithm RSA -out "!CLIENT_PRIVATE_KEY!.pem" -pkeyopt rsa_keygen_bits:2048
    openssl pkcs8 -topk8 -nocrypt -in "!CLIENT_PRIVATE_KEY!.pem" -outform DER -out "!CLIENT_PRIVATE_KEY!.der"
    del "!CLIENT_PRIVATE_KEY!.pem"

    :: Extract public key in X.509 DER format
    openssl rsa -pubout -in "!CLIENT_PRIVATE_KEY!.der" -outform DER -out "!CLIENT_PUBLIC_KEY!.der"
)

echo Key pair generation complete. Keys stored in %KEY_DIR%
pause