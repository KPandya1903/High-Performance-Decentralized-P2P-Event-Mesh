package com.eventmesh.business;

import com.eventmesh.grpc.*;
import com.eventmesh.resource.HashUtil;
import com.eventmesh.resource.LocalHashTable;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigInteger;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class ChordNode {
    private static final Logger logger = LoggerFactory.getLogger(ChordNode.class);
    private static final int FINGER_TABLE_SIZE = 160;
    private static final int STABILIZE_INTERVAL_MS = 5000;
    private static final int FIX_FINGERS_INTERVAL_MS = 5000;
    private static final int CHECK_PREDECESSOR_INTERVAL_MS = 5000;

    private final String nodeId;
    private final String address;
    private final LocalHashTable hashTable;
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    private NodeInfo predecessor;
    private final NodeInfo[] fingerTable;
    private int nextFingerToFix = 0;

    private final Map<String, ManagedChannel> channelCache = new ConcurrentHashMap<>();
    private final Map<String, DHTServiceGrpc.DHTServiceBlockingStub> stubCache = new ConcurrentHashMap<>();

    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(3);
    private final EventBroker eventBroker;

    public ChordNode(String address) {
        this.address = address;
        this.nodeId = HashUtil.hash(address);
        this.hashTable = new LocalHashTable();
        this.fingerTable = new NodeInfo[FINGER_TABLE_SIZE];
        this.eventBroker = new EventBroker(this);

        NodeInfo selfInfo = NodeInfo.newBuilder()
                .setId(nodeId)
                .setAddress(address)
                .setExists(true)
                .build();

        for (int i = 0; i < FINGER_TABLE_SIZE; i++) {
            fingerTable[i] = selfInfo;
        }

        startBackgroundTasks();
        logger.info("ChordNode initialized: id={}, address={}", HashUtil.formatId(nodeId), address);
    }

    public String getNodeId() {
        return nodeId;
    }

    public String getAddress() {
        return address;
    }

    public LocalHashTable getHashTable() {
        return hashTable;
    }

    public EventBroker getEventBroker() {
        return eventBroker;
    }

    public NodeInfo getNodeInfo() {
        return NodeInfo.newBuilder()
                .setId(nodeId)
                .setAddress(address)
                .setExists(true)
                .build();
    }

    public void join(String knownNodeAddress) {
        if (knownNodeAddress == null || knownNodeAddress.isEmpty()) {
            logger.info("Creating new ring");
            return;
        }

        try {
            DHTServiceGrpc.DHTServiceBlockingStub stub = getStub(knownNodeAddress);
            NodeInfo successor = stub.findSuccessor(
                FindSuccessorRequest.newBuilder().setKey(nodeId).build()
            );

            lock.writeLock().lock();
            try {
                fingerTable[0] = successor;
            } finally {
                lock.writeLock().unlock();
            }

            logger.info("Joined ring via {}, successor is {}",
                knownNodeAddress, HashUtil.formatId(successor.getId()));
        } catch (Exception e) {
            logger.error("Failed to join ring via {}", knownNodeAddress, e);
        }
    }

    public NodeInfo findSuccessor(String keyId) {
        lock.readLock().lock();
        try {
            BigInteger keyBigInt = new BigInteger(keyId, 16);
            BigInteger nodeBigInt = new BigInteger(nodeId, 16);
            BigInteger successorBigInt = new BigInteger(fingerTable[0].getId(), 16);

            if (HashUtil.inRange(keyBigInt, nodeBigInt, successorBigInt, false, true)) {
                return fingerTable[0];
            }

            NodeInfo closestPrecedingNode = closestPrecedingNode(keyId);

            if (closestPrecedingNode.getId().equals(nodeId)) {
                return fingerTable[0];
            }

            try {
                DHTServiceGrpc.DHTServiceBlockingStub stub = getStub(closestPrecedingNode.getAddress());
                return stub.findSuccessor(FindSuccessorRequest.newBuilder().setKey(keyId).build());
            } catch (Exception e) {
                logger.error("Failed to contact node {} during findSuccessor",
                    closestPrecedingNode.getAddress(), e);
                return fingerTable[0];
            }
        } finally {
            lock.readLock().unlock();
        }
    }

    private NodeInfo closestPrecedingNode(String keyId) {
        BigInteger keyBigInt = new BigInteger(keyId, 16);
        BigInteger nodeBigInt = new BigInteger(nodeId, 16);

        for (int i = FINGER_TABLE_SIZE - 1; i >= 0; i--) {
            NodeInfo finger = fingerTable[i];
            if (finger == null || !finger.getExists()) continue;

            BigInteger fingerBigInt = new BigInteger(finger.getId(), 16);

            if (HashUtil.inRange(fingerBigInt, nodeBigInt, keyBigInt, false, false)) {
                if (isNodeAlive(finger.getAddress())) {
                    return finger;
                }
            }
        }

        return getNodeInfo();
    }

    public void notifyNode(NodeInfo potentialPredecessor) {
        lock.writeLock().lock();
        try {
            if (predecessor == null || !predecessor.getExists()) {
                predecessor = potentialPredecessor;
                logger.debug("Set predecessor to {}", HashUtil.formatId(potentialPredecessor.getId()));
                return;
            }

            BigInteger potentialPredBigInt = new BigInteger(potentialPredecessor.getId(), 16);
            BigInteger currentPredBigInt = new BigInteger(predecessor.getId(), 16);
            BigInteger nodeBigInt = new BigInteger(nodeId, 16);

            if (HashUtil.inRange(potentialPredBigInt, currentPredBigInt, nodeBigInt, false, false)) {
                predecessor = potentialPredecessor;
                logger.debug("Updated predecessor to {}", HashUtil.formatId(potentialPredecessor.getId()));
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    public NodeInfo getPredecessor() {
        lock.readLock().lock();
        try {
            if (predecessor == null) {
                return NodeInfo.newBuilder().setExists(false).build();
            }
            return predecessor;
        } finally {
            lock.readLock().unlock();
        }
    }

    public List<FingerEntry> getFingerTable() {
        lock.readLock().lock();
        try {
            List<FingerEntry> entries = new ArrayList<>();
            BigInteger nodeIdBigInt = new BigInteger(nodeId, 16);

            for (int i = 0; i < FINGER_TABLE_SIZE; i++) {
                BigInteger start = HashUtil.addToId(nodeIdBigInt, (long) Math.pow(2, i));

                FingerEntry entry = FingerEntry.newBuilder()
                        .setStart(i)
                        .setInterval(String.format("[%s, ...)", HashUtil.formatId(start.toString(16))))
                        .setSuccessor(fingerTable[i])
                        .build();

                entries.add(entry);
            }

            return entries;
        } finally {
            lock.readLock().unlock();
        }
    }

    private void startBackgroundTasks() {
        scheduler.scheduleAtFixedRate(this::stabilize,
            STABILIZE_INTERVAL_MS, STABILIZE_INTERVAL_MS, TimeUnit.MILLISECONDS);

        scheduler.scheduleAtFixedRate(this::fixFingers,
            FIX_FINGERS_INTERVAL_MS, FIX_FINGERS_INTERVAL_MS, TimeUnit.MILLISECONDS);

        scheduler.scheduleAtFixedRate(this::checkPredecessor,
            CHECK_PREDECESSOR_INTERVAL_MS, CHECK_PREDECESSOR_INTERVAL_MS, TimeUnit.MILLISECONDS);
    }

    private void stabilize() {
        try {
            NodeInfo successor;
            lock.readLock().lock();
            try {
                successor = fingerTable[0];
            } finally {
                lock.readLock().unlock();
            }

            if (successor.getId().equals(nodeId)) {
                return;
            }

            DHTServiceGrpc.DHTServiceBlockingStub stub = getStub(successor.getAddress());
            NodeInfo x = stub.getPredecessor(GetPredecessorRequest.newBuilder().build());

            if (x.getExists()) {
                BigInteger xBigInt = new BigInteger(x.getId(), 16);
                BigInteger nodeBigInt = new BigInteger(nodeId, 16);
                BigInteger successorBigInt = new BigInteger(successor.getId(), 16);

                if (HashUtil.inRange(xBigInt, nodeBigInt, successorBigInt, false, false)) {
                    lock.writeLock().lock();
                    try {
                        fingerTable[0] = x;
                    } finally {
                        lock.writeLock().unlock();
                    }
                    successor = x;
                }
            }

            stub = getStub(successor.getAddress());
            stub.notify(getNodeInfo());

        } catch (Exception e) {
            logger.debug("Stabilize failed: {}", e.getMessage());
        }
    }

    private void fixFingers() {
        try {
            nextFingerToFix = (nextFingerToFix + 1) % FINGER_TABLE_SIZE;

            BigInteger nodeIdBigInt = new BigInteger(nodeId, 16);
            BigInteger start = HashUtil.addToId(nodeIdBigInt, (long) Math.pow(2, nextFingerToFix));

            NodeInfo successor = findSuccessor(start.toString(16));

            lock.writeLock().lock();
            try {
                fingerTable[nextFingerToFix] = successor;
            } finally {
                lock.writeLock().unlock();
            }

        } catch (Exception e) {
            logger.debug("Fix fingers failed: {}", e.getMessage());
        }
    }

    private void checkPredecessor() {
        NodeInfo pred;
        lock.readLock().lock();
        try {
            pred = predecessor;
        } finally {
            lock.readLock().unlock();
        }

        if (pred != null && pred.getExists()) {
            if (!isNodeAlive(pred.getAddress())) {
                lock.writeLock().lock();
                try {
                    predecessor = null;
                    logger.info("Predecessor {} failed, cleared", HashUtil.formatId(pred.getId()));
                } finally {
                    lock.writeLock().unlock();
                }
            }
        }
    }

    private boolean isNodeAlive(String address) {
        if (address.equals(this.address)) {
            return true;
        }

        try {
            DHTServiceGrpc.DHTServiceBlockingStub stub = getStub(address);
            stub.withDeadlineAfter(2, TimeUnit.SECONDS)
                .ping(PingRequest.newBuilder().build());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private DHTServiceGrpc.DHTServiceBlockingStub getStub(String address) {
        return stubCache.computeIfAbsent(address, addr -> {
            ManagedChannel channel = channelCache.computeIfAbsent(addr,
                a -> ManagedChannelBuilder.forTarget(a)
                    .usePlaintext()
                    .build()
            );
            return DHTServiceGrpc.newBlockingStub(channel);
        });
    }

    public void shutdown() {
        logger.info("Shutting down ChordNode");
        scheduler.shutdown();

        for (ManagedChannel channel : channelCache.values()) {
            channel.shutdown();
        }
    }
}
