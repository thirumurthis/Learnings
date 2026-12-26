package com.grpc.client;

import com.grpc.proto.EventMessage;
import com.grpc.proto.EventStreamServiceGrpc.EventStreamServiceStub;
import com.grpc.proto.SubscribeRequest;
import io.grpc.Context;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class AutoResubscribingClient implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(AutoResubscribingClient.class);

    private final EventStreamServiceStub asyncStub;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicLong lastSequence = new AtomicLong(0);
    private volatile Context.CancellableContext activeStreamContext;

    public AutoResubscribingClient(EventStreamServiceStub asyncStub) {
        this.asyncStub = asyncStub;
    }

    @Override
    public void start() {
        if (running.compareAndSet(false, true)) {
            connectWithBackoff(0);
        }
    }

    private void connectWithBackoff(int attempt) {
        if (!running.get()) {
            return;
        }

        // Exponential backoff capped at 10 seconds
        long delaySeconds = attempt == 0 ? 0 : Math.min(10, (long) Math.pow(2, Math.min(attempt, 4)));

        scheduler.schedule(() -> {
            if (!running.get()) {
                return;
            }

            log.info("Subscribing to gRPC server stream (attempt {}, lastSequence={})", attempt + 1, lastSequence.get());

            SubscribeRequest request = SubscribeRequest.newBuilder()
                    .setClientId("client-pod-1")
                    .setLastReceivedSequence(lastSequence.get())
                    .build();

            // Wrap call in a CancellableContext for clean shutdown
            Context.CancellableContext streamContext = Context.current().withCancellation();
            this.activeStreamContext = streamContext;

            streamContext.run(() -> asyncStub.subscribe(request, new StreamObserver<>() {
                private int currentAttempt = attempt;

                @Override
                public void onNext(EventMessage event) {
                    currentAttempt = 0; // Reset backoff once data flows
                    lastSequence.set(event.getSequence());
                    log.info("Received event [{}]: {}", event.getSequence(), event.getPayload());
                }

                @Override
                public void onError(Throwable t) {
                    log.warn("gRPC stream interrupted ({}). Scheduling reconnect...", t.getMessage());
                    streamContext.close();
                    connectWithBackoff(currentAttempt + 1);
                }

                @Override
                public void onCompleted() {
                    log.info("gRPC stream closed by server. Re-subscribing...");
                    streamContext.close();
                    connectWithBackoff(1);
                }
            }));
        }, delaySeconds, TimeUnit.SECONDS);
    }

    @Override
    public void stop() {
        if (running.compareAndSet(true, false)) {
            if (activeStreamContext != null) {
                activeStreamContext.cancel(null);
            }
            scheduler.shutdownNow();
        }
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }
}
