package com.eventmesh.business;

import com.eventmesh.grpc.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import io.grpc.stub.StreamObserver;

public class EventBroker {
    private static final Logger logger = LoggerFactory.getLogger(EventBroker.class);

    private final ChordNode node;
    private final Map<String, List<StreamObserver<Event>>> listeners = new ConcurrentHashMap<>();

    public EventBroker(ChordNode node) {
        this.node = node;
    }

    public void subscribe(String key, StreamObserver<Event> observer) {
        String keyHash = com.eventmesh.resource.HashUtil.hash(key);

        listeners.computeIfAbsent(key, k -> new CopyOnWriteArrayList<>()).add(observer);

        logger.info("New subscription for key '{}' (hash: {}). Total listeners: {}",
            key, com.eventmesh.resource.HashUtil.formatId(keyHash), listeners.get(key).size());
    }

    public void unsubscribe(String key, StreamObserver<Event> observer) {
        List<StreamObserver<Event>> keyListeners = listeners.get(key);
        if (keyListeners != null) {
            keyListeners.remove(observer);
            if (keyListeners.isEmpty()) {
                listeners.remove(key);
            }
            logger.info("Unsubscribed from key '{}'", key);
        }
    }

    public void publishNewBinding(String key, String value) {
        List<StreamObserver<Event>> keyListeners = listeners.get(key);
        if (keyListeners == null || keyListeners.isEmpty()) {
            return;
        }

        Event event = Event.newBuilder()
                .setKey(key)
                .setTimestamp(System.currentTimeMillis())
                .setNewBinding(NewBinding.newBuilder()
                        .setValue(value)
                        .setResponsibleNode(node.getNodeInfo())
                        .build())
                .build();

        logger.info("Publishing newBinding event for key '{}' to {} listeners",
            key, keyListeners.size());

        List<StreamObserver<Event>> deadObservers = new ArrayList<>();

        for (StreamObserver<Event> observer : keyListeners) {
            try {
                observer.onNext(event);
            } catch (Exception e) {
                logger.warn("Failed to send event to observer, marking for removal", e);
                deadObservers.add(observer);
            }
        }

        for (StreamObserver<Event> deadObserver : deadObservers) {
            keyListeners.remove(deadObserver);
        }
    }

    public void publishMovedBinding(String key, NodeInfo newResponsibleNode, String reason) {
        List<StreamObserver<Event>> keyListeners = listeners.get(key);
        if (keyListeners == null || keyListeners.isEmpty()) {
            return;
        }

        Event event = Event.newBuilder()
                .setKey(key)
                .setTimestamp(System.currentTimeMillis())
                .setMovedBinding(MovedBinding.newBuilder()
                        .setNewResponsibleNode(newResponsibleNode)
                        .setReason(reason)
                        .build())
                .build();

        logger.info("Publishing movedBinding event for key '{}' to {} listeners",
            key, keyListeners.size());

        for (StreamObserver<Event> observer : keyListeners) {
            try {
                observer.onNext(event);
            } catch (Exception e) {
                logger.warn("Failed to send moved event to observer", e);
            }
        }

        listeners.remove(key);
    }

    public void publishDeletedBinding(String key, String reason) {
        List<StreamObserver<Event>> keyListeners = listeners.get(key);
        if (keyListeners == null || keyListeners.isEmpty()) {
            return;
        }

        Event event = Event.newBuilder()
                .setKey(key)
                .setTimestamp(System.currentTimeMillis())
                .setDeletedBinding(DeletedBinding.newBuilder()
                        .setReason(reason)
                        .build())
                .build();

        logger.info("Publishing deletedBinding event for key '{}' to {} listeners",
            key, keyListeners.size());

        for (StreamObserver<Event> observer : keyListeners) {
            try {
                observer.onNext(event);
            } catch (Exception e) {
                logger.warn("Failed to send deleted event to observer", e);
            }
        }
    }

    public Map<String, Integer> getActiveListeners() {
        Map<String, Integer> result = new HashMap<>();
        for (Map.Entry<String, List<StreamObserver<Event>>> entry : listeners.entrySet()) {
            result.put(entry.getKey(), entry.getValue().size());
        }
        return result;
    }

    public int getTotalListenerCount() {
        return listeners.values().stream().mapToInt(List::size).sum();
    }
}
