#!/bin/bash
mkdir -p config/keys
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out config/keys/private.pem
openssl rsa -in config/keys/private.pem -pubout -out config/keys/public.pem
echo "Keys generated in config/keys/"
