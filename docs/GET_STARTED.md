# Get Started in 2 Minutes

The fastest way to see your DHT Event Mesh in action.

## Build

```bash
mvn clean package
```

Wait for: `BUILD SUCCESS` (takes ~1-2 minutes first time)

## Run

Open 3 terminals:

### Terminal 1
```bash
./start-node.sh 5001
```

### Terminal 2
```bash
./start-node.sh 5002 localhost:5001
```

### Terminal 3
```bash
./start-node.sh 5003 localhost:5001
```

## Test

In **Terminal 1**:
```bash
> listenOn temperature
```

In **Terminal 2**:
```bash
> addBinding temperature 72.5
```

**Terminal 1** will display:
```
[EVENT] New binding for key 'temperature':
  Value: 72.5
  Stored at: localhost:5002 (id: 7f8e9d0c...)
```

## Explore

Try these commands in any terminal:

```bash
> info        # Node information
> routes      # Routing table (Chord finger table)
> storage     # Local key-value data
> listeners   # Active event subscriptions
> help        # All available commands
```

## What You Just Did

1. **Built** a distributed hash table with 3 nodes
2. **Distributed** data across nodes using consistent hashing
3. **Streamed** real-time events using gRPC
4. **Implemented** the Chord protocol with O(log N) lookups

## Next Steps

- Read [QUICKSTART.md](QUICKSTART.md) for detailed examples
- Read [DEPLOYMENT.md](DEPLOYMENT.md) for AWS deployment
- Read [ARCHITECTURE.md](ARCHITECTURE.md) for technical deep dive
- Read [TESTING.md](TESTING.md) for comprehensive test scenarios

## Project Structure

```
High-Performance Decentralized P2P Event Mesh/
├── src/main/
│   ├── proto/
│   │   └── dht.proto                    # gRPC service definitions
│   ├── java/com/eventmesh/
│   │   ├── presentation/
│   │   │   ├── DHTNode.java             # CLI application
│   │   │   └── DHTServiceImpl.java      # gRPC server
│   │   ├── business/
│   │   │   ├── ChordNode.java           # Chord DHT protocol
│   │   │   ├── EventBroker.java         # Event publishing
│   │   │   └── EventConsumer.java       # Event consumption
│   │   └── resource/
│   │       ├── HashUtil.java            # Hashing utilities
│   │       └── LocalHashTable.java      # Local storage
│   └── resources/
│       └── logback.xml                  # Logging config
├── pom.xml                              # Maven build
├── start-node.sh                        # Startup script
├── README.md                            # Project overview
├── QUICKSTART.md                        # 5-minute guide
├── DEPLOYMENT.md                        # AWS deployment guide
├── ARCHITECTURE.md                      # Technical documentation
├── TESTING.md                           # Testing guide
├── PROJECT_SUMMARY.md                   # Resume-focused summary
└── GET_STARTED.md                       # This file
```

## Key Features

- **Chord DHT**: O(log N) key lookups with 160-bit hash ring
- **Event Mesh**: Real-time gRPC streaming with pub/sub
- **Self-Healing**: Automatic stabilization and failure detection
- **Consistent Hashing**: Minimal data movement on topology changes
- **Thread-Safe**: Concurrent operations with locks and atomic structures
- **Cloud-Ready**: Deployable on AWS EC2 with documentation

## Tech Stack

- Java 17
- gRPC 1.60.0
- Protocol Buffers 3.25
- Maven 3.6+
- Netty (via gRPC)
- SLF4J + Logback

## Commands Quick Reference

```bash
addBinding <key> <value>   # Store data
get <key>                  # Retrieve data
listenOn <key>             # Subscribe to events
routes                     # Show routing table
listeners                  # Show subscriptions
info                       # Node information
storage                    # Local data
help                       # Command list
exit                       # Shutdown node
```

## Example Session

```bash
# In Terminal 1
> addBinding user:alice alice@example.com
> addBinding user:bob bob@example.com
> addBinding sensor:temp 72.5

> storage
=== Local Storage ===
Key                  Value                          Timestamp
-------------------------------------------------------------------------------
sensor:temp          72.5                           Sat Jan 11 19:45:00 2025

Total entries: 1

> routes
=== Routing Table (Finger Table) ===
Node ID: 3a4b5c6d...
Index Interval              Successor ID              Address
-------------------------------------------------------------------------------
0     [3a4b5c6e, ...)       7f8e9d0c...              localhost:5002
1     [3a4b5c6f, ...)       7f8e9d0c...              localhost:5002
2     [3a4b5c71, ...)       9e8d7c6b...              localhost:5003

Predecessor: localhost:5003 (id: 9e8d7c6b...)

> listenOn user:alice
Key hash: 4f3a2b1c...
Subscribing to: localhost:5002 (id: 7f8e9d0c...)
Listener established for key 'user:alice'
Events will be displayed as they arrive
```

## Troubleshooting

**Port already in use?**
```bash
lsof -ti:5001 | xargs kill -9
```

**Build failed?**
- Ensure Java 17+ installed: `java -version`
- Ensure Maven 3.6+: `mvn -version`

**Nodes not connecting?**
- Wait 10-15 seconds for stabilization
- Ensure all use same hostname (all `localhost`)

## Demo Script for Interviews

1. **Show build**: `mvn clean package`
2. **Start 3 nodes** in separate terminals
3. **Verify ring formation**: `info` and `routes` in each terminal
4. **Add data**: `addBinding user:alice alice@example.com`
5. **Show distribution**: `storage` in all terminals (different keys on each)
6. **Subscribe to events**: `listenOn order:123` in Terminal 1
7. **Trigger event**: `addBinding order:123 pending` in Terminal 2
8. **Show event received** in Terminal 1
9. **Explain Chord protocol**: Point to routing table
10. **Discuss scalability**: O(log N) with 160-bit space
11. **Show fault tolerance**: Kill one node, show recovery

## Resume Talking Points

- "Implemented Chord DHT protocol with O(log N) lookups in 160-bit space"
- "Built event mesh with gRPC streaming for real-time notifications"
- "Achieved self-healing network with automatic stabilization"
- "Designed for AWS EC2 deployment with security groups and systemd"
- "Thread-safe implementation with read-write locks and concurrent collections"
- "1,300 LOC Java with 2,000+ lines of documentation"

## Questions You Can Answer

**Q: How does consistent hashing minimize data movement?**
A: Each node owns keys in range (predecessor, this node]. When a node joins, only keys in that range move. With uniform hash distribution, this is ~K/N keys where K is total keys and N is total nodes.

**Q: How do you handle concurrent writes?**
A: Local storage uses ConcurrentHashMap for lock-free reads/writes. Routing table protected by ReentrantReadWriteLock allowing multiple concurrent readers but exclusive writes.

**Q: What happens when a node fails?**
A: Ping-based health checks detect failure within 2 seconds. Stabilization (every 5s) removes dead node from routing tables. Clients automatically reconnect when keys migrate.

**Q: How do events get delivered in real-time?**
A: gRPC server-side streaming keeps persistent connections. When data changes, EventBroker immediately pushes to all StreamObservers for that key. Sub-millisecond latency on local network.

**Q: How would you scale this to production?**
A: Add virtual nodes (100 per physical) for better distribution, implement data replication to R successors, enable TLS for security, add Prometheus metrics, containerize with Docker, orchestrate with Kubernetes.

## License

MIT License - Free to use for your portfolio and interviews.

---

**Ready to impress interviewers!** 🚀

Start with: `./start-node.sh 5001`
