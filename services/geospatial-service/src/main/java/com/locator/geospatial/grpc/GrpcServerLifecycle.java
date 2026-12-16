package com.locator.geospatial.grpc;

import io.grpc.Server;
import io.grpc.ServerBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@ConditionalOnProperty(prefix = "locator.grpc", name = "enabled", havingValue = "true", matchIfMissing = true)
public class GrpcServerLifecycle implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(GrpcServerLifecycle.class);

    private final GeospatialGrpcService grpcService;
    private final int port;
    private Server server;
    private volatile boolean running;

    public GrpcServerLifecycle(
            GeospatialGrpcService grpcService,
            @Value("${locator.grpc.port:9084}") int port
    ) {
        this.grpcService = grpcService;
        this.port = port;
    }

    @Override
    public void start() {
        try {
            this.server = ServerBuilder.forPort(port)
                    .addService(grpcService)
                    .build()
                    .start();
            this.running = true;
            log.info("Geospatial gRPC server started on port={}", server.getPort());
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to start Geospatial gRPC server on port " + port, ex);
        }
    }

    @Override
    public void stop() {
        if (server != null) {
            server.shutdown();
            this.running = false;
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    public int getPort() {
        return server == null ? -1 : server.getPort();
    }
}
