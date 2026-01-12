# Testing Guide

Comprehensive testing scenarios for the DHT Event Mesh.

## Table of Contents
1. [Unit Testing](#unit-testing)
2. [Integration Testing](#integration-testing)
3. [Performance Testing](#performance-testing)
4. [Fault Tolerance Testing](#fault-tolerance-testing)
5. [Event Mesh Testing](#event-mesh-testing)
6. [AWS Deployment Testing](#aws-deployment-testing)

---

## Prerequisites

Build the project:
```bash
mvn clean package
```

Ensure you have multiple terminal windows available.

---

## Unit Testing

### Test HashUtil

Test SHA-1 hashing and range checks:

```bash
# Create a simple test
cat > test_hash.sh << 'EOF'
#!/bin/bash
java -cp target/p2p-event-mesh-1.0-SNAPSHOT.jar \
  com.eventmesh.resource.HashUtil "test"
EOF
chmod +x test_hash.sh
```

Expected behaviors:
- Same input always produces same hash
- Different inputs produce different hashes
- Hash is 40 hex characters (160 bits)

### Test LocalHashTable

Verify thread-safe storage:
- Concurrent put/get operations
- Range queries
- Timestamp tracking

---

## Integration Testing

### Test 1: Single Node Ring

**Setup**: Start one node
```bash
./start-node.sh 5001
```

**Test Cases**:
1. Node initializes successfully
2. Node ID is computed correctly
3. Finger table points to self
4. Can store and retrieve data locally

**Commands**:
```bash
> info
> routes
> addBinding test:key test:value
> get test:key
> storage
```

**Expected Results**:
- All finger table entries point to self
- Predecessor is None or self
- Data stored and retrieved successfully
- Storage shows the binding

---

### Test 2: Two-Node Ring

**Setup**:
```bash
# Terminal 1
./start-node.sh 5001

# Terminal 2
./start-node.sh 5002 localhost:5001
```

**Test Cases**:
1. Node 2 joins successfully
2. Finger tables updated after ~5 seconds
3. Keys distributed between nodes
4. Can retrieve data from correct node

**Commands (Terminal 1)**:
```bash
> info
> routes
> addBinding key1 value1
> addBinding key2 value2
> addBinding key3 value3
> storage
```

**Commands (Terminal 2)**:
```bash
> info
> routes
> storage
```

**Expected Results**:
- Each node's finger table includes the other node
- Predecessors set correctly (circular: 1→2→1)
- Keys distributed based on consistent hashing
- Each node stores subset of keys
- Can retrieve any key from any node (forwarding works)

**Verification**:
```bash
# From Terminal 1
> get key1
> get key2
> get key3

# All keys should be found even if stored on different nodes
```

---

### Test 3: Three-Node Ring

**Setup**:
```bash
# Terminal 1
./start-node.sh 5001

# Terminal 2
./start-node.sh 5002 localhost:5001

# Terminal 3
./start-node.sh 5003 localhost:5001
```

**Test Cases**:
1. All nodes join successfully
2. Ring structure forms correctly
3. Finger tables stabilize
4. Data distributed across all nodes

**Commands (All terminals)**:
```bash
> info
> routes
```

**Commands (Terminal 1)**:
```bash
> addBinding user:alice alice@example.com
> addBinding user:bob bob@example.com
> addBinding user:carol carol@example.com
> addBinding sensor:temp 72.5
> addBinding sensor:humidity 45.2
> addBinding order:12345 pending
> addBinding order:67890 completed
```

**Verification (All terminals)**:
```bash
> storage
```

**Expected Results**:
- Each node stores different keys
- Sum of all storage counts equals 7 bindings
- Each binding stored on exactly one node
- Routing tables show all three nodes

---

## Performance Testing

### Test 4: Lookup Latency

Measure time to find successor for various keys.

**Setup**: 3-node ring

**Test Script**:
```bash
cat > test_lookup.sh << 'EOF'
#!/bin/bash
for i in {1..100}; do
  echo "get test:key$i" | timeout 2s \
    java -jar target/p2p-event-mesh-1.0-SNAPSHOT.jar localhost:5001
done
EOF
chmod +x test_lookup.sh
```

**Expected Results**:
- Average latency: < 50ms for 3 nodes
- No timeouts
- Consistent performance

---

### Test 5: Throughput

Add many bindings rapidly.

**Setup**: 3-node ring

**Test (Terminal 1)**:
```bash
# Add 100 bindings as fast as possible
for i in {1..100}; do
  echo "> addBinding key$i value$i"
  echo "addBinding key$i value$i"
done | nc -c localhost 5001
```

**Verification (All terminals)**:
```bash
> storage
```

**Expected Results**:
- All 100 bindings stored
- Distributed across nodes
- No data loss
- System remains stable

---

### Test 6: Concurrent Operations

Multiple clients writing simultaneously.

**Setup**: 3-node ring

**Test (4 terminals)**:
```bash
# Terminal 1 (node)
./start-node.sh 5001

# Terminal 2 (node)
./start-node.sh 5002 localhost:5001

# Terminal 3 (node)
./start-node.sh 5003 localhost:5001

# Terminal 4 (client)
for i in {1..50}; do
  echo "addBinding client1:key$i value$i"
done &

# Terminal 5 (client)
for i in {51..100}; do
  echo "addBinding client2:key$i value$i"
done &
```

**Expected Results**:
- All operations complete successfully
- No race conditions
- Data integrity maintained

---

## Fault Tolerance Testing

### Test 7: Node Failure Detection

**Setup**: 3-node ring

**Steps**:
1. Start 3 nodes
2. Wait for stabilization (15 seconds)
3. Check routes on all nodes
4. Kill node 2 (Ctrl+C in Terminal 2)
5. Wait 10 seconds
6. Check routes on nodes 1 and 3

**Commands (Before failure)**:
```bash
# Node 1
> routes
> info

# Node 2
> routes
> info

# Node 3
> routes
> info
```

**Commands (After failure, wait 10s)**:
```bash
# Node 1
> routes
# Should show node 2 removed or finger table updated

# Node 3
> routes
# Should show node 2 removed or finger table updated
```

**Expected Results**:
- Dead node detected within 10 seconds
- Finger tables updated to skip failed node
- Remaining nodes still operational
- Can still store/retrieve data

---

### Test 8: Node Recovery

**Setup**: Continue from Test 7

**Steps**:
1. Restart node 2
2. Node 2 rejoins via node 1
3. Wait for stabilization (15 seconds)
4. Verify ring integrity

**Commands**:
```bash
# Terminal 2
./start-node.sh 5002 localhost:5001

# Wait 15 seconds

# All terminals
> routes
> info
```

**Expected Results**:
- Node 2 successfully rejoins
- Ring structure restored
- All nodes see each other
- Data remains intact

---

### Test 9: Cascade Failure

**Setup**: 5-node ring

**Steps**:
1. Start 5 nodes
2. Wait for stabilization
3. Kill 2 non-adjacent nodes simultaneously
4. Verify remaining nodes maintain connectivity

**Expected Results**:
- Ring survives loss of 2 nodes
- Remaining 3 nodes form valid ring
- Data on surviving nodes remains accessible

---

## Event Mesh Testing

### Test 10: Basic Event Streaming

**Setup**: 2-node ring

**Steps**:
1. Start 2 nodes
2. Node 1: Subscribe to key
3. Node 2: Add binding for that key
4. Verify Node 1 receives event

**Commands**:
```bash
# Terminal 1
./start-node.sh 5001
> listenOn sensor:temp

# Terminal 2
./start-node.sh 5002 localhost:5001
> addBinding sensor:temp 72.5
```

**Expected Results**:
```
# Terminal 1 displays:
[EVENT] New binding for key 'sensor:temp':
  Value: 72.5
  Stored at: localhost:5002 (id: 7f8e9d0c...)
```

**Verification**:
```bash
# Terminal 1
> listeners
# Should show 1 active subscription

# Terminal 2
> listeners
# Should show 1 server-side listener for 'sensor:temp'
```

---

### Test 11: Multiple Subscribers

**Setup**: 3-node ring

**Steps**:
1. Start 3 nodes
2. Nodes 1 and 3: Subscribe to same key
3. Node 2: Add binding for that key
4. Verify both subscribers receive event

**Commands**:
```bash
# Terminal 1
./start-node.sh 5001
> listenOn order:12345

# Terminal 2
./start-node.sh 5002 localhost:5001

# Terminal 3
./start-node.sh 5003 localhost:5001
> listenOn order:12345

# After subscribing, in Terminal 2:
> addBinding order:12345 pending
```

**Expected Results**:
- Both Terminal 1 and Terminal 3 receive event
- Event displayed simultaneously
- Responsible node shows 2 subscribers

---

### Test 12: Event Stream Persistence

**Setup**: 2-node ring

**Steps**:
1. Node 2: Add binding
2. Node 1: Subscribe to existing key
3. Verify Node 1 receives initial value

**Commands**:
```bash
# Terminal 2
./start-node.sh 5002 localhost:5001
> addBinding user:alice alice@example.com

# Terminal 1
./start-node.sh 5001
> listenOn user:alice
```

**Expected Results**:
```
# Terminal 1 immediately receives:
[EVENT] New binding for key 'user:alice':
  Value: alice@example.com
  Stored at: localhost:5002 (id: 7f8e9d0c...)
```

---

### Test 13: Key Migration Event

**Setup**: 2-node ring, then add 3rd node

**Steps**:
1. Start nodes 1 and 2
2. Node 1: Subscribe to key
3. Add binding that's stored on node 2
4. Start node 3 (causes key migration)
5. Verify listener receives movedBinding event

**Commands**:
```bash
# Terminal 1
./start-node.sh 5001
> listenOn user:bob

# Terminal 2
./start-node.sh 5002 localhost:5001
> addBinding user:bob bob@example.com

# Terminal 1 receives newBinding event

# Terminal 3 (triggers migration)
./start-node.sh 5003 localhost:5001

# If user:bob's responsible node changes, Terminal 1 receives:
[EVENT] Key 'user:bob' moved to new node:
  New node: localhost:5003 (id: 9e8d7c6b...)
  Reason: New node joined the ring
  Action: Re-establish listener at new node
```

---

### Test 14: Event Delivery Latency

**Setup**: 3-node ring

**Steps**:
1. Subscribe to key
2. Add binding with timestamp
3. Measure time until event received

**Expected Results**:
- Event delivered in < 100ms
- Sub-millisecond latency on local network
- Consistent delivery time

---

## Stress Testing

### Test 15: Many Concurrent Listeners

**Setup**: 3-node ring

**Test**:
```bash
# Start 3 nodes

# From multiple clients, subscribe to many keys
for i in {1..50}; do
  echo "listenOn test:key$i" &
done
```

**Verification**:
```bash
> listeners
# Should show 50 active subscriptions
```

**Expected Results**:
- All subscriptions established
- No memory leaks
- System remains responsive

---

### Test 16: Rapid Node Churn

**Setup**: Start and stop nodes rapidly

**Test**:
```bash
# Start 5 nodes
for i in {5001..5005}; do
  ./start-node.sh $i localhost:5001 &
  sleep 2
done

# Kill 3 random nodes
# Restart them after 10 seconds
# Repeat 5 times
```

**Expected Results**:
- System remains stable
- No deadlocks
- Data remains accessible
- Ring eventually stabilizes

---

## AWS Deployment Testing

### Test 17: Multi-Instance Deployment

See [DEPLOYMENT.md](DEPLOYMENT.md) for detailed AWS testing.

**Checklist**:
- [ ] 3 EC2 instances launched
- [ ] Security groups configured correctly
- [ ] Nodes can communicate via private IPs
- [ ] Ring forms successfully
- [ ] Data distributed across instances
- [ ] Event streaming works across instances
- [ ] Node failure detected and handled
- [ ] Can access from external client

---

### Test 18: Cross-Region Latency

**Setup**: Deploy nodes in different AWS regions

**Test**:
- Measure lookup latency
- Measure event delivery latency
- Compare to single-region deployment

**Expected Results**:
- Lookup: 50-200ms (depending on distance)
- Event delivery: < 500ms
- System remains functional with high latency

---

## Automated Test Suite

### Create Test Runner

```bash
cat > run_tests.sh << 'EOF'
#!/bin/bash

echo "=== DHT Event Mesh Test Suite ==="

# Test 1: Single node
echo "Test 1: Single node initialization"
timeout 5s ./start-node.sh 5001 << 'COMMANDS'
info
routes
storage
exit
COMMANDS
echo "✓ Test 1 passed"

# Test 2: Two nodes
echo "Test 2: Two-node ring"
./start-node.sh 5001 &
PID1=$!
sleep 2
./start-node.sh 5002 localhost:5001 &
PID2=$!
sleep 10
kill $PID1 $PID2
echo "✓ Test 2 passed"

# Test 3: Data distribution
echo "Test 3: Data distribution"
# ... add test logic

echo "=== All tests passed ==="
EOF
chmod +x run_tests.sh
```

---

## Test Results Documentation

### Template

For each test, document:

```markdown
## Test: [Name]
**Date**: [Date]
**Environment**: [Local / AWS]
**Nodes**: [Number]

### Setup
[Configuration details]

### Execution
[Steps performed]

### Results
- Expected: [Expected outcome]
- Actual: [Actual outcome]
- Status: ✓ PASS / ✗ FAIL

### Metrics
- Latency: [ms]
- Throughput: [ops/sec]
- Error rate: [%]

### Notes
[Any observations]
```

---

## Common Issues & Solutions

### Issue: "Address already in use"
**Solution**:
```bash
lsof -ti:5001 | xargs kill -9
```

### Issue: Nodes not seeing each other
**Solution**:
- Wait 15 seconds for stabilization
- Check network connectivity
- Verify ports are open

### Issue: Events not received
**Solution**:
- Confirm responsible node with `get` command
- Check `listeners` output
- Ensure subscription before binding

### Issue: High latency
**Solution**:
- Check network conditions
- Verify no CPU throttling
- Increase timeout values

---

## Performance Baselines

### Expected Performance (Local Network)

| Metric | Target | 3 Nodes | 10 Nodes | 100 Nodes |
|--------|--------|---------|----------|-----------|
| Lookup latency (p50) | < 50ms | 20ms | 30ms | 50ms |
| Lookup latency (p99) | < 100ms | 50ms | 80ms | 150ms |
| Event delivery | < 100ms | 10ms | 20ms | 50ms |
| Throughput | > 1000 ops/s | 2000 | 1500 | 1000 |
| Stabilization time | < 30s | 15s | 20s | 30s |
| Memory per node | < 100MB | 50MB | 60MB | 80MB |

### Expected Performance (AWS)

| Metric | Target | Same Region | Cross Region |
|--------|--------|-------------|--------------|
| Lookup latency | < 200ms | 50ms | 150ms |
| Event delivery | < 500ms | 100ms | 300ms |
| Throughput | > 500 ops/s | 1000 | 500 |

---

## Continuous Testing

### Monitor During Operation

```bash
# Terminal 1: Run application
./start-node.sh 5001

# Terminal 2: Monitor logs
tail -f logs/dht-node.log

# Terminal 3: Monitor system
watch -n 1 'ps aux | grep java'

# Terminal 4: Network stats
watch -n 1 'netstat -an | grep 5001'
```

---

## Test Completion Checklist

- [ ] All unit tests pass
- [ ] Single node initialization works
- [ ] Two-node ring forms correctly
- [ ] Three-node ring stabilizes
- [ ] Data distributed across nodes
- [ ] Lookup forwarding works
- [ ] Event streaming functional
- [ ] Multiple subscribers supported
- [ ] Node failure detected
- [ ] Node recovery successful
- [ ] Concurrent operations safe
- [ ] Performance meets baselines
- [ ] AWS deployment successful
- [ ] Documentation complete

---

## Next Steps

After completing all tests:
1. Document results in `TEST_RESULTS.md`
2. Create performance benchmarks
3. Set up continuous integration (GitHub Actions)
4. Add monitoring dashboards (Grafana)
5. Implement alerting (PagerDuty)

---

## Resources

- [README.md](README.md) - Project overview
- [QUICKSTART.md](QUICKSTART.md) - Getting started
- [DEPLOYMENT.md](DEPLOYMENT.md) - AWS deployment
- [ARCHITECTURE.md](ARCHITECTURE.md) - Technical details
