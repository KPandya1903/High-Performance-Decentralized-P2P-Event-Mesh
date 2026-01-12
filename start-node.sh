#!/bin/bash

# Start script for DHT Event Mesh Node
# Usage: ./start-node.sh <port> [bootstrap-node]
# Example: ./start-node.sh 5001
# Example: ./start-node.sh 5002 localhost:5001

if [ $# -lt 1 ]; then
    echo "Usage: $0 <port> [bootstrap-node]"
    echo "Example: $0 5001"
    echo "Example: $0 5002 localhost:5001"
    exit 1
fi

PORT=$1
ADDRESS="localhost:$PORT"
BOOTSTRAP=${2:-""}

# Create logs directory if it doesn't exist
mkdir -p logs

# Build if JAR doesn't exist
if [ ! -f "target/p2p-event-mesh-1.0-SNAPSHOT.jar" ]; then
    echo "JAR not found. Building project..."
    mvn clean package

    if [ $? -ne 0 ]; then
        echo "Build failed!"
        exit 1
    fi
fi

# Start the node
echo "Starting DHT node on $ADDRESS"
if [ -z "$BOOTSTRAP" ]; then
    echo "Creating new ring (bootstrap node)"
    java -jar target/p2p-event-mesh-1.0-SNAPSHOT.jar "$ADDRESS"
else
    echo "Joining ring via $BOOTSTRAP"
    java -jar target/p2p-event-mesh-1.0-SNAPSHOT.jar "$ADDRESS" "$BOOTSTRAP"
fi
