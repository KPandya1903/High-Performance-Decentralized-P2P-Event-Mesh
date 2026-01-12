# System Architecture

## Overview

This document describes the architecture of the High-Performance Decentralized P2P Event Mesh, a distributed hash table (DHT) implementation using the Chord protocol enhanced with real-time event streaming capabilities.

## High-Level Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                         Client Layer                             │
│                   (CLI / External Applications)                  │
└────────────────────────────┬────────────────────────────────────┘
                             │
                             │ gRPC Protocol
                             │
┌────────────────────────────▼────────────────────────────────────┐
│                    Presentation Layer                            │
│  ┌─────────────┐                         ┌──────────────────┐   │
│  │   DHTNode   │                         │ DHTServiceImpl   │   │
│  │    (CLI)    │◄────────────────────────┤  (gRPC Server)   │   │
│  └─────────────┘                         └──────────────────┘   │
└────────────────────────────┬────────────────────────────────────┘
                             │
                             │
┌────────────────────────────▼────────────────────────────────────┐
│                      Business Layer                              │
│  ┌──────────────┐  ┌────────────────┐  ┌─────────────────┐     │
│  │  ChordNode   │  │  EventBroker   │  │ EventConsumer   │     │
│  │  (DHT Logic) │──┤ (Pub/Sub)      │  │ (Listener)      │     │
│  └──────────────┘  └────────────────┘  └─────────────────┘     │
└────────────────────────────┬────────────────────────────────────┘
                             │
                             │
┌────────────────────────────▼────────────────────────────────────┐
│                      Resource Layer                              │
│  ┌───────────────┐               ┌────────────────────┐         │
│  │ LocalHashTable│               │     HashUtil       │         │
│  │ (Storage)     │               │  (SHA-1 Hashing)   │         │
│  └───────────────┘               └────────────────────┘         │
└─────────────────────────────────────────────────────────────────┘
```

## Component Details

### 1. Presentation Layer

#### DHTNode (Main Application)
**File**: [DHTNode.java](src/main/java/com/eventmesh/presentation/DHTNode.java)

**Responsibilities**:
- Initialize gRPC server
- Process CLI commands from user
- Coordinate between CLI and business logic
- Manage EventConsumer instances for client-side subscriptions

**Key Methods**:
```java
runCLI()              // Main command loop
addBinding()          // Store key-value pair
getBinding()          // Retrieve value
listenOn()            // Subscribe to events
showRoutes()          // Display finger table
showListeners()       // Show active subscriptions
```

#### DHTServiceImpl (gRPC Server)
**File**: [DHTServiceImpl.java](src/main/java/com/eventmesh/presentation/DHTServiceImpl.java)

**Responsibilities**:
- Implement gRPC service interface
- Handle incoming RPC requests from other nodes
- Delegate to ChordNode business logic
- Manage server-side event streaming

**Implemented RPCs**:
```protobuf
findSuccessor()       // Locate responsible node
getBindings()         // Retrieve all local data
addBinding()          // Store key-value pair
notify()              // Chord stabilization
getPredecessor()      // Get predecessor node
getFingerTable()      // Get routing table
listenOn()            // Server-side event streaming
ping()                // Health check
```

### 2. Business Layer

#### ChordNode (Core DHT Logic)
**File**: [ChordNode.java](src/main/java/com/eventmesh/business/ChordNode.java)

**Responsibilities**:
- Implement Chord protocol
- Maintain finger table (routing table)
- Perform successor/predecessor lookups
- Execute background stabilization
- Coordinate with EventBroker

**Key Components**:
```java
// State
nodeId                // SHA-1 hash of address
fingerTable[160]      // Routing table entries
predecessor           // Previous node in ring

// Core Operations
findSuccessor(keyId)  // O(log N) lookup
join(knownNode)       // Join existing ring
notifyNode()          // Update predecessor

// Background Tasks (ScheduledExecutorService)
stabilize()           // Every 5s: update successor/predecessor
fixFingers()          // Every 5s: update one finger table entry
checkPredecessor()    // Every 5s: verify predecessor alive
```

**Chord Protocol Implementation**:
```
Ring Structure:
    Node A (id: 0x3a4b...)
         ↑ ↓
    Node B (id: 0x7f8e...)
         ↑ ↓
    Node C (id: 0x9e8d...)
         ↑ ↓
       (back to A)

Finger Table (Node A):
  finger[0] → successor of (A + 2^0)
  finger[1] → successor of (A + 2^1)
  finger[2] → successor of (A + 2^2)
  ...
  finger[159] → successor of (A + 2^159)
```

#### EventBroker (Server-Side Pub/Sub)
**File**: [EventBroker.java](src/main/java/com/eventmesh/business/EventBroker.java)

**Responsibilities**:
- Manage server-side event subscriptions
- Publish events to subscribers
- Handle subscriber lifecycle (add/remove)
- Clean up dead connections

**Event Types**:
```java
publishNewBinding(key, value)      // New data stored
publishMovedBinding(key, newNode)  // Key migrated to new node
publishDeletedBinding(key)         // Data removed
```

**Data Structure**:
```java
Map<String, List<StreamObserver<Event>>> listeners
// key → list of active gRPC stream observers
```

#### EventConsumer (Client-Side Listener)
**File**: [EventConsumer.java](src/main/java/com/eventmesh/business/EventConsumer.java)

**Responsibilities**:
- Establish client-side gRPC stream
- Receive and display events
- Handle connection errors
- Automatic reconnection on key migration

**Lifecycle**:
```
1. Start: Create gRPC channel to responsible node
2. Subscribe: Send Subscription message with key
3. Listen: Asynchronously receive Event messages
4. Handle MovedBinding: Reconnect to new node
5. Stop: Cleanup channel on shutdown
```

### 3. Resource Layer

#### LocalHashTable (Storage)
**File**: [LocalHashTable.java](src/main/java/com/eventmesh/resource/LocalHashTable.java)

**Responsibilities**:
- Store key-value pairs locally
- Thread-safe operations (ConcurrentHashMap)
- Range queries for key migration
- Timestamp tracking

**Data Structure**:
```java
class StoredValue {
    String value;
    long timestamp;
}

ConcurrentHashMap<String, StoredValue> storage
```

#### HashUtil (Utilities)
**File**: [HashUtil.java](src/main/java/com/eventmesh/resource/HashUtil.java)

**Responsibilities**:
- SHA-1 hashing (160-bit)
- Range checking for Chord protocol
- ID arithmetic with modulo ring size

**Key Functions**:
```java
hash(input)                           // SHA-1 hash as hex string
hashToBigInt(input)                   // Hash as BigInteger
inRange(id, start, end, inclusive)    // Check if id in (start, end]
addToId(id, offset)                   // (id + offset) mod 2^160
```

## Protocol Buffers Definitions

**File**: [dht.proto](src/main/proto/dht.proto)

### Service Definition
```protobuf
service DHTService {
  // Chord Operations
  rpc findSuccessor(FindSuccessorRequest) returns (NodeInfo);
  rpc notify(NodeInfo) returns (NotifyResponse);
  rpc getPredecessor(GetPredecessorRequest) returns (NodeInfo);

  // Data Operations
  rpc getBindings(GetBindingsRequest) returns (BindingList);
  rpc addBinding(AddBindingRequest) returns (AddBindingResponse);

  // Event Mesh (Server-Side Streaming)
  rpc listenOn(Subscription) returns (stream Event);

  // Monitoring
  rpc getFingerTable(GetFingerTableRequest) returns (FingerTableResponse);
  rpc ping(PingRequest) returns (PingResponse);
}
```

### Key Message Types
```protobuf
message Event {
  string key = 1;
  int64 timestamp = 2;
  oneof event_type {
    NewBinding new_binding = 3;
    MovedBinding moved_binding = 4;
    DeletedBinding deleted_binding = 5;
  }
}
```

## Data Flow Examples

### 1. Adding a Binding

```
Client                Node A              Node B (responsible)
  |                     |                        |
  |--addBinding(k,v)--->|                        |
  |                     |---findSuccessor(k)---->|
  |                     |<---NodeInfo B----------|
  |                     |                        |
  |                     |---addBinding(k,v)----->|
  |                     |                        | [Store locally]
  |                     |                        | [Notify listeners]
  |                     |<---Success-------------|
  |<--Response----------|                        |
```

### 2. Event Streaming

```
Client                Node A (subscriber)       Node B (publisher)
  |                     |                              |
  |--listenOn(k)------->|                              |
  |                     |---findSuccessor(k)---------->|
  |                     |<---NodeInfo B----------------|
  |                     |                              |
  |                     |===gRPC Stream (listenOn)====>|
  |                     |                              | [Register subscriber]
  |                     |<===Initial value (if exists)=|
  |                     |                              |
  |                     |          ...                 |
  |                     |                              |
  |                     |                              | [addBinding called]
  |                     |<===Event(newBinding)=========|
  |<--Display event-----|                              |
```

### 3. Node Join and Stabilization

```
New Node C          Existing Node A       Existing Node B
    |                     |                     |
    |--join(A)----------->|                     |
    |                     |--findSuccessor----->|
    |                     |<--NodeInfo----------|
    |<--successor---------|                     |
    |                     |                     |
    |                [Stabilize runs]           |
    |                     |--getPredecessor()-->|
    |                     |<--NodeInfo C--------|
    |                     |                     |
    |                     |--notify(C)--------->|
    |                     |                     | [Update predecessor]
    |                     |                     |
    |<------movedBinding events if keys migrate-----|
```

## Concurrency Model

### Thread Safety Mechanisms

1. **ChordNode**:
   - `ReentrantReadWriteLock` for finger table and predecessor
   - Multiple readers, single writer
   - Background tasks use `ScheduledExecutorService`

2. **LocalHashTable**:
   - `ConcurrentHashMap` for storage
   - Lock-free reads and writes

3. **EventBroker**:
   - `ConcurrentHashMap` for listener map
   - `CopyOnWriteArrayList` for subscriber lists
   - Safe concurrent modifications during iteration

### Background Task Scheduling

```java
ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(3);

// Three background tasks run concurrently
scheduler.scheduleAtFixedRate(stabilize, 5s, 5s);
scheduler.scheduleAtFixedRate(fixFingers, 5s, 5s);
scheduler.scheduleAtFixedRate(checkPredecessor, 5s, 5s);
```

## Performance Characteristics

### Time Complexity

| Operation | Complexity | Notes |
|-----------|------------|-------|
| findSuccessor | O(log N) | Using finger table |
| join | O(log² N) | Initial successor + stabilization |
| stabilize | O(log N) | Per round |
| fixFingers | O(log N) | Per finger |
| addBinding | O(log N) | Includes findSuccessor |
| getBinding | O(log N) | Includes findSuccessor |
| listenOn (subscribe) | O(log N) | Includes findSuccessor |
| Event push | O(1) | Direct to subscribers |

### Space Complexity

| Component | Space | Notes |
|-----------|-------|-------|
| Finger table | O(log N) | 160 entries |
| Local storage | O(K/N) | K keys distributed across N nodes |
| Listener map | O(S) | S active subscriptions |
| Channel cache | O(C) | C connected nodes |

### Network Characteristics

- **Message Size**:
  - FindSuccessor: ~200 bytes
  - Event: ~500 bytes (including payload)
  - Stabilize: ~100 bytes

- **Event Latency**: Sub-millisecond for local network (gRPC streaming)
- **Throughput**: Limited by network bandwidth and CPU for hashing

## Fault Tolerance

### Node Failure Detection

1. **Ping timeout**: 2 seconds for health checks
2. **Predecessor check**: Every 5 seconds
3. **Stabilization**: Repairs broken links every 5 seconds

### Recovery Mechanisms

1. **Successor list**: Maintain multiple successors (not implemented, can be added)
2. **Redundant storage**: Replicate data to successors (not implemented, can be added)
3. **Listener migration**: Clients automatically reconnect when keys move

### Data Consistency

- **Eventual consistency**: Stabilization converges to correct state
- **No strong consistency**: Concurrent updates may be lost
- **Partitionable**: Network splits are eventually healed

## Scalability

### Horizontal Scaling

- Add nodes dynamically with `join(knownNode)`
- Keys automatically redistributed via consistent hashing
- O(K/N) data per node where K = total keys, N = nodes

### Bottlenecks

1. **Bootstrap node**: Single point of contact for joins (can be mitigated with multiple entry points)
2. **Hot keys**: Popular keys create load on responsible node (can be mitigated with caching)
3. **Network bandwidth**: Event streaming with many subscribers

## Security Considerations

**Current Implementation** (Proof of Concept):
- No authentication
- No encryption (plaintext gRPC)
- No authorization

**Production Recommendations**:
1. **TLS/SSL**: Enable gRPC TLS for encrypted communication
2. **Authentication**: Add API keys or JWT tokens
3. **Authorization**: Role-based access control for operations
4. **Rate limiting**: Prevent DoS attacks
5. **Input validation**: Sanitize keys and values

## Extension Points

### 1. Data Replication
Add successor list and replicate data to R successors:
```java
List<NodeInfo> successorList;
void replicateToSuccessors(String key, String value);
```

### 2. Persistent Storage
Replace in-memory HashMap with disk-backed storage:
```java
interface StorageBackend {
    void put(String key, String value);
    Optional<String> get(String key);
}
// Implementations: RocksDB, LevelDB, SQLite
```

### 3. Load Balancing
Add virtual nodes for better distribution:
```java
int VIRTUAL_NODES = 100;
for (int i = 0; i < VIRTUAL_NODES; i++) {
    String virtualId = hash(address + ":" + i);
}
```

### 4. Query Language
Support complex queries beyond simple key lookup:
```java
rpc query(QueryRequest) returns (QueryResponse);
// WHERE, ORDER BY, LIMIT, etc.
```

## Testing Strategy

### Unit Tests
- HashUtil: Range checks, ID arithmetic
- LocalHashTable: CRUD operations, concurrency
- ChordNode: Finger table updates, stabilization logic

### Integration Tests
- Multi-node ring formation
- Data distribution across nodes
- Event streaming with multiple subscribers
- Node failure and recovery

### Load Tests
- 1000+ concurrent operations
- Network latency simulation
- Node churn (rapid join/leave)

## Monitoring and Observability

### Metrics to Track
- Lookup latency (p50, p95, p99)
- Event delivery latency
- Finger table accuracy
- Storage distribution (key count per node)
- Active connections
- Failed lookups / retries

### Logging Levels
- **INFO**: Node lifecycle events, data operations
- **DEBUG**: Stabilization, finger fixes, routing decisions
- **WARN**: Failed connections, dead subscribers
- **ERROR**: Unhandled exceptions, critical failures

See [logback.xml](src/main/resources/logback.xml) for configuration.

## References

- **Chord Paper**: "Chord: A Scalable Peer-to-peer Lookup Service for Internet Applications" (Stoica et al., 2001)
- **gRPC Documentation**: https://grpc.io/docs/languages/java/
- **Protocol Buffers**: https://protobuf.dev/
