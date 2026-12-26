package com.grpc.client;

import com.grpc.proto.EventStreamServiceGrpc;
import org.springframework.context.annotation.Configuration;
import org.springframework.grpc.client.ImportGrpcClients;

@Configuration
@ImportGrpcClients(
        target = "event-server",
        types = EventStreamServiceGrpc.EventStreamServiceStub.class
)
public class GrpcClientConfig {
}

