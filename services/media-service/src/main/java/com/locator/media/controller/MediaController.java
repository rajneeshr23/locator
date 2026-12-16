package com.locator.media.controller;

import com.locator.common.security.LocatorUserPrincipal;
import com.locator.media.dto.request.CreateUploadUrlRequest;
import com.locator.media.dto.response.MediaMetadataResponse;
import com.locator.media.dto.response.SignedUrlResponse;
import com.locator.media.dto.response.UploadUrlResponse;
import com.locator.media.service.MediaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/media")
@Tag(name = "Media", description = "Presigned object upload, verification, sanitization, and signed read URLs")
public class MediaController {

    private final MediaService mediaService;

    public MediaController(MediaService mediaService) {
        this.mediaService = mediaService;
    }

    @PostMapping("/upload-url")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a presigned MinIO/S3 upload URL for a reference photo or delivery proof")
    public UploadUrlResponse createUploadUrl(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @Valid @RequestBody CreateUploadUrlRequest request
    ) {
        return mediaService.createUploadUrl(principal, request);
    }

    @PostMapping({"/{mediaId}/confirm", "/{mediaId}/complete"})
    @Operation(summary = "Confirm upload, validate magic bytes, strip EXIF, generate thumbnail, and publish event")
    public MediaMetadataResponse confirmUpload(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID mediaId
    ) {
        return mediaService.confirmUpload(principal, mediaId);
    }

    @GetMapping("/{mediaId}/url")
    @Operation(summary = "Generate fresh presigned download URLs for confirmed media")
    public SignedUrlResponse getSignedUrl(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID mediaId
    ) {
        return mediaService.getSignedDownloadUrls(principal, mediaId);
    }

    @GetMapping("/{mediaId}")
    @Operation(summary = "Retrieve media metadata and signed read URLs")
    public MediaMetadataResponse getMetadata(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID mediaId
    ) {
        return mediaService.getMetadata(principal, mediaId);
    }

    @GetMapping("/by-destination/{destinationId}")
    @Operation(summary = "List confirmed reference images associated with a destination")
    public List<MediaMetadataResponse> listByDestination(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID destinationId
    ) {
        return mediaService.listByDestination(principal, destinationId);
    }

    @DeleteMapping("/{mediaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete media metadata and remove stored object and thumbnail")
    public void deleteMedia(
            @AuthenticationPrincipal LocatorUserPrincipal principal,
            @PathVariable UUID mediaId
    ) {
        mediaService.deleteMedia(principal, mediaId);
    }
}
