package com.locator.location.clients;

import com.locator.location.dto.CoordinateDto;
import com.locator.location.dto.CorridorSegmentDto;
import com.locator.proto.common.v1.Coordinate;
import com.locator.proto.geospatial.v1.EntranceDto;
import com.locator.proto.geospatial.v1.GeospatialQueryServiceGrpc;
import com.locator.proto.geospatial.v1.NearbyEntrancesResponse;
import com.locator.proto.geospatial.v1.NearbyQueryRequest;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Optional read-only gRPC integration to geospatial-service for lightweight entrance-corridor snapping hints.
 * Never throws on transient geospatial outage so location tracking degrades cleanly to Kalman filtering.
 */
@Component
public class GeospatialCorridorClient {

    private static final Logger log = LoggerFactory.getLogger(GeospatialCorridorClient.class);

    private final boolean enabled;
    private final String target;
    private ManagedChannel channel;

    public GeospatialCorridorClient(
            @Value("${locator.geospatial.grpc-enabled:false}") boolean enabled,
            @Value("${locator.geospatial.grpc-target:localhost:9084}") String target
    ) {
        this.enabled = enabled;
        this.target = target;
    }

    public List<CorridorSegmentDto> findNearbyCorridorSegments(double latitude, double longitude, int radiusMeters) {
        if (!enabled) {
            return List.of();
        }
        try {
            GeospatialQueryServiceGrpc.GeospatialQueryServiceBlockingStub stub =
                    GeospatialQueryServiceGrpc.newBlockingStub(getOrCreateChannel())
                            .withDeadlineAfter(400, TimeUnit.MILLISECONDS);
            NearbyEntrancesResponse response = stub.findNearbyEntrances(
                    NearbyQueryRequest.newBuilder()
                            .setCoordinate(Coordinate.newBuilder()
                                    .setLatitude(latitude)
                                    .setLongitude(longitude)
                                    .build())
                            .setRadiusMeters(Math.max(25, radiusMeters))
                            .setLimit(5)
                            .build()
            );
            return response.getEntrancesList().stream()
                    .map(this::entranceApproachSegment)
                    .toList();
        } catch (Exception ex) {
            log.debug("Geospatial corridor hint lookup unavailable: {}", ex.getMessage());
            return List.of();
        }
    }

    private CorridorSegmentDto entranceApproachSegment(EntranceDto entrance) {
        double lat = entrance.getCoordinate().getLatitude();
        double lon = entrance.getCoordinate().getLongitude();
        return new CorridorSegmentDto(
                entrance.getName(),
                new CoordinateDto(lat, lon, 5.0),
                new CoordinateDto(lat + 0.0001, lon, 5.0)
        );
    }

    private synchronized ManagedChannel getOrCreateChannel() {
        if (channel == null || channel.isShutdown()) {
            channel = ManagedChannelBuilder.forTarget(target).usePlaintext().build();
        }
        return channel;
    }

    @PreDestroy
    void shutdown() {
        if (channel != null) {
            channel.shutdownNow();
        }
    }
}
