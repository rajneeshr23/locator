package com.locator.media.grpc;

import com.locator.common.error.LocatorException;
import com.locator.media.service.MediaService;
import com.locator.proto.media.v1.GetMediaRequest;
import com.locator.proto.media.v1.MediaDownloadDto;
import com.locator.proto.media.v1.MediaQueryServiceGrpc;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class MediaGrpcService extends MediaQueryServiceGrpc.MediaQueryServiceImplBase {

    private final MediaService mediaService;

    public MediaGrpcService(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    @Override
    public void getMediaDownloadUrl(GetMediaRequest request, StreamObserver<MediaDownloadDto> responseObserver) {
        UUID mediaId;
        try {
            mediaId = UUID.fromString(request.getMediaId());
        } catch (IllegalArgumentException ex) {
            responseObserver.onError(Status.INVALID_ARGUMENT
                    .withDescription("media_id must be a valid UUID")
                    .asRuntimeException());
            return;
        }

        try {
            MediaService.InternalMediaDownloadInfo info = mediaService.getDownloadUrlForInternalGrpc(mediaId);
            MediaDownloadDto.Builder builder = MediaDownloadDto.newBuilder()
                    .setMediaId(info.mediaId().toString())
                    .setStorageKey(info.storageKey())
                    .setContentType(info.contentType())
                    .setSignedDownloadUrl(info.downloadUrl())
                    .setExpiresAtIso(info.expiresAt().toString());
            if (info.description() != null) {
                builder.setDescription(info.description());
            }
            responseObserver.onNext(builder.build());
            responseObserver.onCompleted();
        } catch (LocatorException ex) {
            Status grpcStatus = switch (ex.getStatus().value()) {
                case 404 -> Status.NOT_FOUND;
                case 400 -> Status.FAILED_PRECONDITION;
                case 403 -> Status.PERMISSION_DENIED;
                default -> Status.INTERNAL;
            };
            responseObserver.onError(grpcStatus.withDescription(ex.getMessage()).asRuntimeException());
        }
    }
}
