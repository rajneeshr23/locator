package com.locator.geospatial.grpc;

import com.locator.common.domain.CoordinateDto;
import com.locator.common.error.LocatorException;
import com.locator.geospatial.dto.request.GeofenceCheckRequest;
import com.locator.geospatial.dto.response.GeofenceCheckResponse;
import com.locator.geospatial.service.BuildingService;
import com.locator.geospatial.service.EntranceAndHandoverService;
import com.locator.proto.geospatial.v1.BuildingDto;
import com.locator.proto.geospatial.v1.EntranceDto;
import com.locator.proto.geospatial.v1.GeospatialQueryServiceGrpc;
import com.locator.proto.geospatial.v1.GetBuildingRequest;
import com.locator.proto.geospatial.v1.GetEntranceRequest;
import com.locator.proto.geospatial.v1.NearbyEntrancesResponse;
import com.locator.proto.geospatial.v1.NearbyHandoverPointsResponse;
import com.locator.proto.geospatial.v1.NearbyQueryRequest;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.function.Supplier;

@Service
public class GeospatialGrpcService extends GeospatialQueryServiceGrpc.GeospatialQueryServiceImplBase {

    private final BuildingService buildingService;
    private final EntranceAndHandoverService entranceAndHandoverService;
    private final GeospatialProtoMapper protoMapper;

    public GeospatialGrpcService(
            BuildingService buildingService,
            EntranceAndHandoverService entranceAndHandoverService,
            GeospatialProtoMapper protoMapper
    ) {
        this.buildingService = buildingService;
        this.entranceAndHandoverService = entranceAndHandoverService;
        this.protoMapper = protoMapper;
    }

    @Override
    public void getBuilding(GetBuildingRequest request, StreamObserver<BuildingDto> responseObserver) {
        respond(responseObserver, () -> protoMapper.toProto(
                buildingService.getBuilding(UUID.fromString(request.getBuildingId()))));
    }

    @Override
    public void getEntrance(GetEntranceRequest request, StreamObserver<EntranceDto> responseObserver) {
        respond(responseObserver, () -> protoMapper.toProto(
                entranceAndHandoverService.getEntrance(UUID.fromString(request.getEntranceId()))));
    }

    @Override
    public void findNearbyEntrances(
            NearbyQueryRequest request,
            StreamObserver<NearbyEntrancesResponse> responseObserver
    ) {
        respond(responseObserver, () -> {
            int radius = request.getRadiusMeters() > 0 ? request.getRadiusMeters() : 250;
            int limit = request.getLimit() > 0 ? request.getLimit() : 20;
            var items = entranceAndHandoverService.findNearbyEntrances(
                    request.getCoordinate().getLatitude(),
                    request.getCoordinate().getLongitude(),
                    radius,
                    limit
            );
            var builder = NearbyEntrancesResponse.newBuilder();
            items.forEach(item -> builder.addEntrances(protoMapper.toProto(item)));
            return builder.build();
        });
    }

    @Override
    public void findNearbyHandoverPoints(
            NearbyQueryRequest request,
            StreamObserver<NearbyHandoverPointsResponse> responseObserver
    ) {
        respond(responseObserver, () -> {
            int radius = request.getRadiusMeters() > 0 ? request.getRadiusMeters() : 250;
            int limit = request.getLimit() > 0 ? request.getLimit() : 20;
            var items = entranceAndHandoverService.findNearbyHandoverPoints(
                    request.getCoordinate().getLatitude(),
                    request.getCoordinate().getLongitude(),
                    radius,
                    limit
            );
            var builder = NearbyHandoverPointsResponse.newBuilder();
            items.forEach(item -> builder.addHandoverPoints(protoMapper.toProto(item)));
            return builder.build();
        });
    }

    @Override
    public void checkGeofence(
            com.locator.proto.geospatial.v1.GeofenceCheckRequest request,
            StreamObserver<com.locator.proto.geospatial.v1.GeofenceCheckResponse> responseObserver
    ) {
        respond(responseObserver, () -> {
            double radius = request.getRadiusMeters() > 0 ? request.getRadiusMeters() : 50.0;
            GeofenceCheckResponse res = buildingService.checkGeofence(new GeofenceCheckRequest(
                    UUID.fromString(request.getBuildingId()),
                    new CoordinateDto(request.getCoordinate().getLatitude(), request.getCoordinate().getLongitude(), null),
                    radius
            ));
            return com.locator.proto.geospatial.v1.GeofenceCheckResponse.newBuilder()
                    .setInsideBoundary(res.insideBoundary())
                    .setWithinRadius(res.withinRadius())
                    .setDistanceMeters(res.distanceMeters())
                    .build();
        });
    }

    private <T> void respond(StreamObserver<T> observer, Supplier<T> action) {
        try {
            observer.onNext(action.get());
            observer.onCompleted();
        } catch (LocatorException ex) {
            Status status = ex.getStatus().value() == 404 ? Status.NOT_FOUND : Status.INVALID_ARGUMENT;
            observer.onError(status.withDescription(ex.getMessage()).asRuntimeException());
        } catch (IllegalArgumentException ex) {
            observer.onError(Status.INVALID_ARGUMENT.withDescription(ex.getMessage()).asRuntimeException());
        }
    }
}
