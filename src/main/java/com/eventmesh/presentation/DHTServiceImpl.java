package com.eventmesh.presentation;

import com.eventmesh.business.ChordNode;
import com.eventmesh.grpc.*;
import com.eventmesh.resource.LocalHashTable;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public class DHTServiceImpl extends DHTServiceGrpc.DHTServiceImplBase {
    private static final Logger logger = LoggerFactory.getLogger(DHTServiceImpl.class);
    private final ChordNode node;

    public DHTServiceImpl(ChordNode node) {
        this.node = node;
    }

    @Override
    public void findSuccessor(FindSuccessorRequest request, StreamObserver<NodeInfo> responseObserver) {
        try {
            NodeInfo successor = node.findSuccessor(request.getKey());
            responseObserver.onNext(successor);
            responseObserver.onCompleted();
        } catch (Exception e) {
            logger.error("Error in findSuccessor", e);
            responseObserver.onError(e);
        }
    }

    @Override
    public void getBindings(GetBindingsRequest request, StreamObserver<BindingList> responseObserver) {
        try {
            Map<String, LocalHashTable.StoredValue> allData = node.getHashTable().getAll();

            BindingList.Builder builder = BindingList.newBuilder();
            for (Map.Entry<String, LocalHashTable.StoredValue> entry : allData.entrySet()) {
                builder.addBindings(Binding.newBuilder()
                        .setKey(entry.getKey())
                        .setValue(entry.getValue().getValue())
                        .setTimestamp(entry.getValue().getTimestamp())
                        .build());
            }

            responseObserver.onNext(builder.build());
            responseObserver.onCompleted();
        } catch (Exception e) {
            logger.error("Error in getBindings", e);
            responseObserver.onError(e);
        }
    }

    @Override
    public void addBinding(AddBindingRequest request, StreamObserver<AddBindingResponse> responseObserver) {
        try {
            String key = request.getKey();
            String value = request.getValue();
            String keyHash = com.eventmesh.resource.HashUtil.hash(key);

            NodeInfo responsibleNode = node.findSuccessor(keyHash);

            if (responsibleNode.getId().equals(node.getNodeId())) {
                node.getHashTable().put(key, value);

                node.getEventBroker().publishNewBinding(key, value);

                logger.info("Stored binding locally: {} -> {}", key, value);

                responseObserver.onNext(AddBindingResponse.newBuilder()
                        .setSuccess(true)
                        .setMessage("Binding stored successfully")
                        .setResponsibleNode(node.getNodeInfo())
                        .build());
                responseObserver.onCompleted();
            } else {
                logger.info("Forwarding binding to responsible node: {}",
                    responsibleNode.getAddress());

                responseObserver.onNext(AddBindingResponse.newBuilder()
                        .setSuccess(false)
                        .setMessage("Not responsible for this key")
                        .setResponsibleNode(responsibleNode)
                        .build());
                responseObserver.onCompleted();
            }
        } catch (Exception e) {
            logger.error("Error in addBinding", e);
            responseObserver.onError(e);
        }
    }

    @Override
    public void notify(NodeInfo request, StreamObserver<NotifyResponse> responseObserver) {
        try {
            node.notifyNode(request);
            responseObserver.onNext(NotifyResponse.newBuilder()
                    .setAcknowledged(true)
                    .build());
            responseObserver.onCompleted();
        } catch (Exception e) {
            logger.error("Error in notify", e);
            responseObserver.onError(e);
        }
    }

    @Override
    public void getPredecessor(GetPredecessorRequest request, StreamObserver<NodeInfo> responseObserver) {
        try {
            responseObserver.onNext(node.getPredecessor());
            responseObserver.onCompleted();
        } catch (Exception e) {
            logger.error("Error in getPredecessor", e);
            responseObserver.onError(e);
        }
    }

    @Override
    public void getFingerTable(GetFingerTableRequest request, StreamObserver<FingerTableResponse> responseObserver) {
        try {
            List<FingerEntry> entries = node.getFingerTable();
            responseObserver.onNext(FingerTableResponse.newBuilder()
                    .addAllEntries(entries)
                    .build());
            responseObserver.onCompleted();
        } catch (Exception e) {
            logger.error("Error in getFingerTable", e);
            responseObserver.onError(e);
        }
    }

    @Override
    public void listenOn(Subscription request, StreamObserver<Event> responseObserver) {
        String key = request.getKey();
        String subscriberId = request.getSubscriberId();

        logger.info("New listener registered: key='{}', subscriber={}", key, subscriberId);

        node.getEventBroker().subscribe(key, responseObserver);

        Optional<LocalHashTable.StoredValue> existingValue = node.getHashTable().get(key);
        if (existingValue.isPresent()) {
            Event initialEvent = Event.newBuilder()
                    .setKey(key)
                    .setTimestamp(System.currentTimeMillis())
                    .setNewBinding(NewBinding.newBuilder()
                            .setValue(existingValue.get().getValue())
                            .setResponsibleNode(node.getNodeInfo())
                            .build())
                    .build();

            try {
                responseObserver.onNext(initialEvent);
                logger.info("Sent initial value for key '{}' to new subscriber", key);
            } catch (Exception e) {
                logger.warn("Failed to send initial value to subscriber", e);
            }
        }
    }

    @Override
    public void ping(PingRequest request, StreamObserver<PingResponse> responseObserver) {
        try {
            responseObserver.onNext(PingResponse.newBuilder()
                    .setAlive(true)
                    .setNodeInfo(node.getNodeInfo())
                    .build());
            responseObserver.onCompleted();
        } catch (Exception e) {
            logger.error("Error in ping", e);
            responseObserver.onError(e);
        }
    }
}
