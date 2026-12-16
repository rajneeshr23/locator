package com.locator.media.grpc;

import io.grpc.Server;
import io.grpc.ServerBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnProperty(name = "locator.grpc.enabled", havingValue = "true", matchIfMissing = true)
public class MediaGrpcServerLifecycle implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(MediaGrpcServerLifecycle.class);

    private final MediaGrpcService mediaGrpcService;

    public MediaGrpcServerLifecycle(MediaGrpcService mediaGrpcService) {
        this.mediaGrpcService = mediaGrpcService;
    }

    @Value("${locator.grpc.port:9085}")
    private int grpcPort;

    private volatile boolean running;
    private Server server;

    @Override
    public void start() {
        if (running) {
            return;
        }
        try {
            server = ServerBuilder.forPort(grpcPort)
                    .addService(mediaGrpcService)
                    .build()
                    .start();
            running = true;
            log.info("Started MediaQueryService gRPC server on port {}", server.getPort());
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to start Media gRPC server on port " + grpcPort, ex);
        }
    }

    @Override
    public void stop() {
        running = false;
        if (server != null) {
            server.shutdown();
            try {
                if (!server.awaitTermination(5, TimeUnit.SECONDS)) {
                    server.shutdownNow();
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                server.shutdownNow();
            }
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    public int getPort() {
        return server != null ? server.getPort() : grpcPort;
    }
}
