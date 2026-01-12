package com.eventmesh.business;

import com.eventmesh.grpc.*;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

public class EventConsumer {
    private static final Logger logger = LoggerFactory.getLogger(EventConsumer.class);

    private final String key;
    private final String targetAddress;
    private final String subscriberId;
    private ManagedChannel channel;
    private final AtomicBoolean active = new AtomicBoolean(false);
    private final CountDownLatch shutdownLatch = new CountDownLatch(1);

    public EventConsumer(String key, String targetAddress) {
        this.key = key;
        this.targetAddress = targetAddress;
        this.subscriberId = UUID.randomUUID().toString();
    }

    public void start() {
        if (!active.compareAndSet(false, true)) {
            logger.warn("EventConsumer already active for key '{}'", key);
            return;
        }

        channel = ManagedChannelBuilder.forTarget(targetAddress)
                .usePlaintext()
                .build();

        DHTServiceGrpc.DHTServiceStub asyncStub = DHTServiceGrpc.newStub(channel);

        Subscription subscription = Subscription.newBuilder()
                .setKey(key)
                .setSubscriberId(subscriberId)
                .build();

        logger.info("Starting event consumer for key '{}' on node {}", key, targetAddress);

        asyncStub.listenOn(subscription, new StreamObserver<Event>() {
            @Override
            public void onNext(Event event) {
                handleEvent(event);
            }

            @Override
            public void onError(Throwable t) {
                logger.error("Error in event stream for key '{}': {}", key, t.getMessage());
                active.set(false);
                shutdownLatch.countDown();
            }

            @Override
            public void onCompleted() {
                logger.info("Event stream completed for key '{}'", key);
                active.set(false);
                shutdownLatch.countDown();
            }
        });
    }

    private void handleEvent(Event event) {
        logger.info("Received event for key '{}' at timestamp {}", event.getKey(), event.getTimestamp());

        switch (event.getEventTypeCase()) {
            case NEW_BINDING:
                NewBinding newBinding = event.getNewBinding();
                System.out.println("\n[EVENT] New binding for key '" + event.getKey() + "':");
                System.out.println("  Value: " + newBinding.getValue());
                System.out.println("  Stored at: " + newBinding.getResponsibleNode().getAddress() +
                    " (id: " + com.eventmesh.resource.HashUtil.formatId(newBinding.getResponsibleNode().getId()) + ")");
                break;

            case MOVED_BINDING:
                MovedBinding movedBinding = event.getMovedBinding();
                System.out.println("\n[EVENT] Key '" + event.getKey() + "' moved to new node:");
                System.out.println("  New node: " + movedBinding.getNewResponsibleNode().getAddress() +
                    " (id: " + com.eventmesh.resource.HashUtil.formatId(movedBinding.getNewResponsibleNode().getId()) + ")");
                System.out.println("  Reason: " + movedBinding.getReason());
                System.out.println("  Action: Re-establish listener at new node");

                stop();
                reconnectToNewNode(movedBinding.getNewResponsibleNode().getAddress());
                break;

            case DELETED_BINDING:
                DeletedBinding deletedBinding = event.getDeletedBinding();
                System.out.println("\n[EVENT] Key '" + event.getKey() + "' deleted:");
                System.out.println("  Reason: " + deletedBinding.getReason());
                break;

            default:
                logger.warn("Unknown event type: {}", event.getEventTypeCase());
        }
    }

    private void reconnectToNewNode(String newAddress) {
        logger.info("Reconnecting listener for key '{}' to new node {}", key, newAddress);

        EventConsumer newConsumer = new EventConsumer(key, newAddress);
        newConsumer.start();
    }

    public void stop() {
        if (active.compareAndSet(true, false)) {
            logger.info("Stopping event consumer for key '{}'", key);
            if (channel != null) {
                channel.shutdown();
            }
        }
    }

    public boolean isActive() {
        return active.get();
    }

    public String getKey() {
        return key;
    }

    public void awaitTermination() throws InterruptedException {
        shutdownLatch.await();
    }
}
