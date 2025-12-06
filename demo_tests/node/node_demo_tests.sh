#!/bin/bash

# Check if the configuration file argument is provided
if [ -z "$1" ]; then
    echo "Usage: $0 config-file"
    exit 1
fi

# Set the paths
JAR_NAME_NODE="node.jar"
CONFIG_FILE="$1"

# Run 4 instances of NodeDemo with different node IDs
for i in {0..3}; do
    java -jar "$JAR_NAME_NODE" "$CONFIG_FILE" "$i" &
done

wait