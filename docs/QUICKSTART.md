# Quick Start Guide

Get your DHT Event Mesh running in 5 minutes.

## Prerequisites

- Java 17+
- Maven 3.6+

## Build

```bash
mvn clean package
```

This will:
1. Generate gRPC Java code from `.proto` files
2. Compile all Java sources
3. Create an executable JAR in `target/`

## Run 3-Node Network Locally

### Terminal 1: Start Bootstrap Node
```bash
./start-node.sh 5001
```

Wait for:
```
================================================
  DHT Event Mesh Node
================================================
Node ID: 3a4b5c6d...
Address: localhost:5001
Type 'help' for available commands
================================================

>
```

### Terminal 2: Start Second Node
```bash
./start-node.sh 5002 localhost:5001
```

### Terminal 3: Start Third Node
```bash
./start-node.sh 5003 localhost:5001
```

## Verify Network Formation

In any terminal:
```bash
> info
Node ID (full): 3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b
Node ID (short): 3a4b5c6d...
Address: localhost:5001
Local storage size: 0 entries
Predecessor: localhost:5003 (id: 9e8d7c6b...)
Active listeners: 0

> routes
=== Routing Table (Finger Table) ===
Node ID: 3a4b5c6d...
Index Interval              Successor ID              Address
-------------------------------------------------------------------------------
0     [3a4b5c6e, ...)       7f8e9d0c...              localhost:5002
1     [3a4b5c6f, ...)       7f8e9d0c...              localhost:5002
2     [3a4b5c71, ...)       9e8d7c6b...              localhost:5003
...

Predecessor: localhost:5003 (id: 9e8d7c6b...)
```

## Test DHT Operations

### Add Data (Terminal 1)
```bash
> addBinding user:alice alice@example.com
Key hash: 4f3a2b1c...
Responsible node: localhost:5002 (id: 7f8e9d0c...)

> addBinding user:bob bob@example.com
Key hash: 8c7d6e5f...
Responsible node: localhost:5003 (id: 9e8d7c6b...)

> addBinding sensor:temp 72.5
Key hash: 2a1b0c9d...
Responsible node: localhost:5001 (id: 3a4b5c6d...)
Binding stored locally: sensor:temp -> 72.5
```

### Verify Distribution (All Terminals)
```bash
> storage
=== Local Storage ===
Key                  Value                          Timestamp
-------------------------------------------------------------------------------
sensor:temp          72.5                           Sat Jan 11 19:30:45 2025

Total entries: 1
```

Each node should have different keys based on consistent hashing.

### Retrieve Data (Any Terminal)
```bash
> get user:alice
Key hash: 4f3a2b1c...
Responsible node: localhost:5002 (id: 7f8e9d0c...)
Value: alice@example.com
Stored at: Sat Jan 11 19:30:42 2025
```

## Test Event Streaming

### Subscribe to Events (Terminal 1)
```bash
> listenOn order:12345
Key hash: 5d4c3b2a...
Subscribing to: localhost:5002 (id: 7f8e9d0c...)
Listener established for key 'order:12345'
Events will be displayed as they arrive
```

### Trigger Event (Terminal 2)
```bash
> addBinding order:12345 pending
Key hash: 5d4c3b2a...
Responsible node: localhost:5002 (id: 7f8e9d0c...)
Binding stored locally: order:12345 -> pending
```

### Terminal 1 Receives Event
```
[EVENT] New binding for key 'order:12345':
  Value: pending
  Stored at: localhost:5002 (id: 7f8e9d0c...)
```

### Update the Value (Terminal 3)
```bash
> addBinding order:12345 completed
```

### Terminal 1 Receives Update
```
[EVENT] New binding for key 'order:12345':
  Value: completed
  Stored at: localhost:5002 (id: 7f8e9d0c...)
```

## Test Fault Tolerance

### View Active Listeners (Terminal 2)
```bash
> listeners
=== Active Event Listeners ===
Server-side listeners (clients subscribed to this node):
  Key: 'order:12345' - 1 subscriber(s)

Client-side listeners (this node subscribed to others):
  No active subscriptions

Total listeners: 1
```

### Simulate Node Failure
Kill Terminal 2 (Ctrl+C or `exit`)

Wait 10-15 seconds for stabilization...

### Check Network Status (Terminal 1)
```bash
> routes
=== Routing Table (Finger Table) ===
Node ID: 3a4b5c6d...
Index Interval              Successor ID              Address
-------------------------------------------------------------------------------
0     [3a4b5c6e, ...)       9e8d7c6b...              localhost:5003
1     [3a4b5c6f, ...)       9e8d7c6b...              localhost:5003
...

Predecessor: localhost:5003 (id: 9e8d7c6b...)
```

The failed node (localhost:5002) is removed from the finger table.

### Restart Node 2
```bash
./start-node.sh 5002 localhost:5001
```

Network automatically re-integrates the node.

## Test Key Migration

When a new node joins, keys may need to migrate to maintain consistent hashing.

### Subscribe to Key (Terminal 1)
```bash
> listenOn user:carol carol@example.com
```

### Add New Node (Terminal 4)
```bash
./start-node.sh 5004 localhost:5001
```

If the new node becomes responsible for `user:carol`, Terminal 1 will receive:

```
[EVENT] Key 'user:carol' moved to new node:
  New node: localhost:5004 (id: 1a2b3c4d...)
  Reason: New node joined the ring
  Action: Re-establish listener at new node
```

The listener automatically reconnects to the new responsible node.

## Common Commands Reference

```bash
# DHT Operations
addBinding <key> <value>    # Store key-value pair
get <key>                   # Retrieve value

# Event Mesh
listenOn <key>              # Subscribe to events

# Monitoring
routes                      # View routing table
listeners                   # Show event subscriptions
info                        # Node information
storage                     # Local data

# Utility
help                        # Show commands
exit                        # Shutdown node
```

## What's Happening Under the Hood?

### Chord Protocol
- Each node maintains a **finger table** with O(log N) entries
- **Stabilization** runs every 5 seconds to update routing
- **Successor finding** uses recursive forwarding through the ring

### Event Mesh
- **Server-side streaming**: gRPC keeps connections open for push notifications
- **Automatic migration**: When keys move, clients are notified and reconnect
- **Thread-safe**: Concurrent subscriptions use CopyOnWriteArrayList

### Hash Distribution
- **SHA-1 hashing**: 160-bit identifier space (2^160 possible keys)
- **Consistent hashing**: Minimal key movement when nodes join/leave
- **Interval-based**: Each node owns keys in range (predecessor, this node]

## Troubleshooting

### "Address already in use"
Port is still bound from previous run.
```bash
# Find and kill process
lsof -ti:5001 | xargs kill -9

# Or use different port
./start-node.sh 5005
```

### Nodes not seeing each other
Ensure all nodes use same hostname (all `localhost` or all IPs, not mixed).

### Events not received
- Verify listener is on responsible node: Check `listenOn` output
- Ensure network is stabilized: Wait 10-15 seconds after node joins
- Check `listeners` command to see active subscriptions

## Next Steps

- Read [README.md](README.md) for architecture details
- See [DEPLOYMENT.md](DEPLOYMENT.md) for AWS deployment
- Explore the code in `src/main/java/com/eventmesh/`

## Clean Up

Stop all nodes:
```bash
# In each terminal
> exit
```

Clean build artifacts:
```bash
mvn clean
rm -rf logs/
```
