package com.grpc.server;

import com.grpc.proto.EventMessage;
import com.grpc.proto.EventStreamServiceGrpc;
import com.grpc.proto.SubscribeRequest;
import io.grpc.stub.ServerCallStreamObserver;
import io.grpc.stub.StreamObserver;
import org.springframework.grpc.server.service.GrpcService;
import org.springframework.scheduling.annotation.Scheduled;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@GrpcService
public class EventStreamGrpcService extends EventStreamServiceGrpc.EventStreamServiceImplBase {

    private final Set<StreamObserver<EventMessage>> subscribers = ConcurrentHashMap.newKeySet();
    private final AtomicLong sequenceGenerator = new AtomicLong(0);

    @Override
    public void subscribe(SubscribeRequest request, StreamObserver<EventMessage> responseObserver) {
        ServerCallStreamObserver<EventMessage> serverObserver =
                (ServerCallStreamObserver<EventMessage>) responseObserver;

        subscribers.add(serverObserver);

        // Clean up subscriber when client disconnects or pod terminates
        serverObserver.setOnCancelHandler(() -> subscribers.remove(serverObserver));
        serverObserver.setOnCloseHandler(() -> subscribers.remove(serverObserver));
    }

    // Call this method whenever your server wants to push an event to all connected clients
    public void broadcastEvent(String payload) {
        long seq = sequenceGenerator.incrementAndGet();
        EventMessage message = EventMessage.newBuilder()
                .setSequence(seq)
                .setPayload(payload)
                .build();

        for (StreamObserver<EventMessage> subscriber : subscribers) {
            try {
                subscriber.onNext(message);
            } catch (Exception e) {
                subscribers.remove(subscriber);
            }
        }
    }

    @Scheduled(fixedRateString = "${app.scheduler.interval-ms:60000}")
    public void publishMinuteEvent() {
        if (!subscribers.isEmpty()) {
            broadcastEvent("Periodic 1-minute event at " + java.time.Instant.now());
        }
    }
}
