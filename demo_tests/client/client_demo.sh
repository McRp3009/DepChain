#!/bin/bash

# Check if the configuration file and port arguments are provided
if [ -z "$1" ]; then
    echo "Usage: $0 config-file port name behavior"
    exit 1
fi

if [ -z "$2" ]; then
    echo "Usage: $0 config-file port name behavior"
    exit 1
fi

if [ -z "$3" ]; then
    echo "Usage: $0 config-file port name behavior"
    exit 1
fi

if [ -z "$4" ]; then
    echo "Usage: $0 config-file port name behavior"
    exit 1
fi

# Set the paths
JAR_NAME_CLIENT="client.jar"
CONFIG_FILE="$1"
PORT="$2"
NAME="$3"
BEHAVIOR="$4"

# Run the client instance
nohup java -jar "$JAR_NAME_CLIENT" "$CONFIG_FILE" "$PORT" "$NAME" "$BEHAVIOR" > /dev/null 2>&1 &

exit 0