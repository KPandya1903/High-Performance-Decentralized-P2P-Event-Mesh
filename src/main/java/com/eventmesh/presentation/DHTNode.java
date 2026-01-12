package com.eventmesh.presentation;

import com.eventmesh.business.ChordNode;
import com.eventmesh.business.EventConsumer;
import com.eventmesh.grpc.*;
import com.eventmesh.resource.HashUtil;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class DHTNode {
    private static final Logger logger = LoggerFactory.getLogger(DHTNode.class);

    private final ChordNode chordNode;
    private final Server server;
    private final Map<String, EventConsumer> activeConsumers = new ConcurrentHashMap<>();

    public DHTNode(String address, String knownNodeAddress) throws IOException {
        this.chordNode = new ChordNode(address);

        this.server = ServerBuilder.forPort(getPort(address))
                .addService(new DHTServiceImpl(chordNode))
                .build();

        this.server.start();
        logger.info("gRPC Server started on port {}", getPort(address));

        if (knownNodeAddress != null && !knownNodeAddress.isEmpty()) {
            chordNode.join(knownNodeAddress);
        }

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            logger.info("Shutting down gRPC server");
            shutdown();
        }));
    }

    private int getPort(String address) {
        return Integer.parseInt(address.split(":")[1]);
    }

    public void shutdown() {
        if (server != null) {
            server.shutdown();
        }
        for (EventConsumer consumer : activeConsumers.values()) {
            consumer.stop();
        }
        chordNode.shutdown();
    }

    public void runCLI() {
        printWelcome();

        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
        String line;

        try {
            while ((line = reader.readLine()) != null) {
                line = line.trim();

                if (line.isEmpty()) {
                    continue;
                }

                String[] parts = line.split("\\s+", 3);
                String command = parts[0].toLowerCase();

                try {
                    switch (command) {
                        case "help":
                            printHelp();
                            break;

                        case "addbinding":
                            if (parts.length < 3) {
                                System.out.println("Usage: addBinding <key> <value>");
                                break;
                            }
                            addBinding(parts[1], parts[2]);
                            break;

                        case "get":
                            if (parts.length < 2) {
                                System.out.println("Usage: get <key>");
                                break;
                            }
                            getBinding(parts[1]);
                            break;

                        case "listenon":
                            if (parts.length < 2) {
                                System.out.println("Usage: listenOn <key>");
                                break;
                            }
                            listenOn(parts[1]);
                            break;

                        case "routes":
                            showRoutes();
                            break;

                        case "listeners":
                            showListeners();
                            break;

                        case "info":
                            showNodeInfo();
                            break;

                        case "storage":
                            showLocalStorage();
                            break;

                        case "exit":
                        case "quit":
                            System.out.println("Shutting down...");
                            shutdown();
                            return;

                        default:
                            System.out.println("Unknown command: " + command);
                            System.out.println("Type 'help' for available commands");
                    }
                } catch (Exception e) {
                    System.err.println("Error executing command: " + e.getMessage());
                    logger.error("Command execution error", e);
                }

                System.out.print("\n> ");
            }
        } catch (IOException e) {
            logger.error("Error reading input", e);
        }
    }

    private void printWelcome() {
        System.out.println("================================================");
        System.out.println("  DHT Event Mesh Node");
        System.out.println("================================================");
        System.out.println("Node ID: " + HashUtil.formatId(chordNode.getNodeId()));
        System.out.println("Address: " + chordNode.getAddress());
        System.out.println("Type 'help' for available commands");
        System.out.println("================================================\n");
        System.out.print("> ");
    }

    private void printHelp() {
        System.out.println("\nAvailable Commands:");
        System.out.println("  addBinding <key> <value>  - Add a key-value pair to the DHT");
        System.out.println("  get <key>                 - Retrieve a value from the DHT");
        System.out.println("  listenOn <key>            - Subscribe to events for a key");
        System.out.println("  routes                    - Display routing table (finger table)");
        System.out.println("  listeners                 - Show active event listeners");
        System.out.println("  info                      - Display node information");
        System.out.println("  storage                   - Show local key-value storage");
        System.out.println("  help                      - Show this help message");
        System.out.println("  exit/quit                 - Shutdown the node");
    }

    private void addBinding(String key, String value) {
        String keyHash = HashUtil.hash(key);
        NodeInfo responsibleNode = chordNode.findSuccessor(keyHash);

        System.out.println("Key hash: " + HashUtil.formatId(keyHash));
        System.out.println("Responsible node: " + responsibleNode.getAddress() +
            " (id: " + HashUtil.formatId(responsibleNode.getId()) + ")");

        if (responsibleNode.getId().equals(chordNode.getNodeId())) {
            chordNode.getHashTable().put(key, value);
            chordNode.getEventBroker().publishNewBinding(key, value);
            System.out.println("Binding stored locally: " + key + " -> " + value);
        } else {
            try {
                ManagedChannel channel = ManagedChannelBuilder.forTarget(responsibleNode.getAddress())
                        .usePlaintext()
                        .build();

                DHTServiceGrpc.DHTServiceBlockingStub stub = DHTServiceGrpc.newBlockingStub(channel);

                AddBindingResponse response = stub.addBinding(
                    AddBindingRequest.newBuilder()
                        .setKey(key)
                        .setValue(value)
                        .build()
                );

                System.out.println("Result: " + response.getMessage());

                channel.shutdown();
            } catch (Exception e) {
                System.err.println("Failed to add binding: " + e.getMessage());
            }
        }
    }

    private void getBinding(String key) {
        String keyHash = HashUtil.hash(key);
        NodeInfo responsibleNode = chordNode.findSuccessor(keyHash);

        System.out.println("Key hash: " + HashUtil.formatId(keyHash));
        System.out.println("Responsible node: " + responsibleNode.getAddress() +
            " (id: " + HashUtil.formatId(responsibleNode.getId()) + ")");

        if (responsibleNode.getId().equals(chordNode.getNodeId())) {
            Optional<com.eventmesh.resource.LocalHashTable.StoredValue> value =
                chordNode.getHashTable().get(key);

            if (value.isPresent()) {
                System.out.println("Value: " + value.get().getValue());
                System.out.println("Stored at: " + new Date(value.get().getTimestamp()));
            } else {
                System.out.println("Key not found in local storage");
            }
        } else {
            try {
                ManagedChannel channel = ManagedChannelBuilder.forTarget(responsibleNode.getAddress())
                        .usePlaintext()
                        .build();

                DHTServiceGrpc.DHTServiceBlockingStub stub = DHTServiceGrpc.newBlockingStub(channel);

                BindingList bindings = stub.getBindings(GetBindingsRequest.newBuilder().build());

                boolean found = false;
                for (Binding binding : bindings.getBindingsList()) {
                    if (binding.getKey().equals(key)) {
                        System.out.println("Value: " + binding.getValue());
                        System.out.println("Stored at: " + new Date(binding.getTimestamp()));
                        found = true;
                        break;
                    }
                }

                if (!found) {
                    System.out.println("Key not found on responsible node");
                }

                channel.shutdown();
            } catch (Exception e) {
                System.err.println("Failed to get binding: " + e.getMessage());
            }
        }
    }

    private void listenOn(String key) {
        String keyHash = HashUtil.hash(key);
        NodeInfo responsibleNode = chordNode.findSuccessor(keyHash);

        System.out.println("Key hash: " + HashUtil.formatId(keyHash));
        System.out.println("Subscribing to: " + responsibleNode.getAddress() +
            " (id: " + HashUtil.formatId(responsibleNode.getId()) + ")");

        EventConsumer consumer = new EventConsumer(key, responsibleNode.getAddress());
        activeConsumers.put(key, consumer);

        consumer.start();

        System.out.println("Listener established for key '" + key + "'");
        System.out.println("Events will be displayed as they arrive");
    }

    private void showRoutes() {
        System.out.println("\n=== Routing Table (Finger Table) ===");
        System.out.println("Node ID: " + HashUtil.formatId(chordNode.getNodeId()));

        List<FingerEntry> entries = chordNode.getFingerTable();

        System.out.println(String.format("%-5s %-20s %-25s %-15s", "Index", "Interval", "Successor ID", "Address"));
        System.out.println("-------------------------------------------------------------------------------");

        Set<String> seenSuccessors = new HashSet<>();
        for (int i = 0; i < Math.min(10, entries.size()); i++) {
            FingerEntry entry = entries.get(i);
            String successorId = HashUtil.formatId(entry.getSuccessor().getId());

            if (!seenSuccessors.contains(successorId)) {
                System.out.println(String.format("%-5d %-20s %-25s %-15s",
                    entry.getStart(),
                    entry.getInterval(),
                    successorId,
                    entry.getSuccessor().getAddress()));
                seenSuccessors.add(successorId);
            }
        }

        NodeInfo pred = chordNode.getPredecessor();
        System.out.println("\nPredecessor: " +
            (pred.getExists() ? pred.getAddress() + " (id: " + HashUtil.formatId(pred.getId()) + ")" : "None"));
    }

    private void showListeners() {
        System.out.println("\n=== Active Event Listeners ===");

        Map<String, Integer> brokerListeners = chordNode.getEventBroker().getActiveListeners();

        if (brokerListeners.isEmpty()) {
            System.out.println("No active server-side listeners");
        } else {
            System.out.println("Server-side listeners (clients subscribed to this node):");
            for (Map.Entry<String, Integer> entry : brokerListeners.entrySet()) {
                System.out.println("  Key: '" + entry.getKey() + "' - " + entry.getValue() + " subscriber(s)");
            }
        }

        System.out.println("\nClient-side listeners (this node subscribed to others):");
        if (activeConsumers.isEmpty()) {
            System.out.println("  No active subscriptions");
        } else {
            for (Map.Entry<String, EventConsumer> entry : activeConsumers.entrySet()) {
                System.out.println("  Key: '" + entry.getKey() + "' - " +
                    (entry.getValue().isActive() ? "ACTIVE" : "INACTIVE"));
            }
        }

        System.out.println("\nTotal listeners: " + chordNode.getEventBroker().getTotalListenerCount());
    }

    private void showNodeInfo() {
        System.out.println("\n=== Node Information ===");
        System.out.println("Node ID (full): " + chordNode.getNodeId());
        System.out.println("Node ID (short): " + HashUtil.formatId(chordNode.getNodeId()));
        System.out.println("Address: " + chordNode.getAddress());
        System.out.println("Local storage size: " + chordNode.getHashTable().size() + " entries");

        NodeInfo pred = chordNode.getPredecessor();
        System.out.println("Predecessor: " +
            (pred.getExists() ? pred.getAddress() + " (id: " + HashUtil.formatId(pred.getId()) + ")" : "None"));

        System.out.println("Active listeners: " + chordNode.getEventBroker().getTotalListenerCount());
    }

    private void showLocalStorage() {
        System.out.println("\n=== Local Storage ===");

        Map<String, com.eventmesh.resource.LocalHashTable.StoredValue> data = chordNode.getHashTable().getAll();

        if (data.isEmpty()) {
            System.out.println("No data stored locally");
            return;
        }

        System.out.println(String.format("%-20s %-30s %-25s", "Key", "Value", "Timestamp"));
        System.out.println("-------------------------------------------------------------------------------");

        for (Map.Entry<String, com.eventmesh.resource.LocalHashTable.StoredValue> entry : data.entrySet()) {
            System.out.println(String.format("%-20s %-30s %-25s",
                entry.getKey(),
                entry.getValue().getValue(),
                new Date(entry.getValue().getTimestamp())));
        }

        System.out.println("\nTotal entries: " + data.size());
    }

    public static void main(String[] args) {
        if (args.length < 1) {
            System.err.println("Usage: java DHTNode <address> [known-node-address]");
            System.err.println("Example: java DHTNode localhost:5001");
            System.err.println("Example: java DHTNode localhost:5002 localhost:5001");
            System.exit(1);
        }

        String address = args[0];
        String knownNodeAddress = args.length > 1 ? args[1] : null;

        try {
            DHTNode node = new DHTNode(address, knownNodeAddress);
            node.runCLI();
        } catch (IOException e) {
            logger.error("Failed to start DHT node", e);
            System.exit(1);
        }
    }
}
