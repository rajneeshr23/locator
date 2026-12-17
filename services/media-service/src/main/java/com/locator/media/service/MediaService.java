package com.locator.media.service;

import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.media.domain.entity.ReferenceImageEntity;
import com.locator.media.domain.event.ReferenceImageUploadedPayload;
import com.locator.media.domain.model.MediaCategory;
import com.locator.media.domain.model.MediaUploadStatus;
import com.locator.media.dto.request.CreateUploadUrlRequest;
import com.locator.media.dto.response.MediaMetadataResponse;
import com.locator.media.dto.response.SignedUrlResponse;
import com.locator.media.dto.response.UploadUrlResponse;
import com.locator.media.mapper.MediaMapper;
import com.locator.media.messaging.OutboxWriter;
import com.locator.media.repository.ReferenceImageRepository;
import com.locator.media.storage.ImageSanitizer;
import com.locator.media.storage.MinioStorageService;
import com.locator.media.storage.StorageProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class MediaService {

    private static final Logger log = LoggerFactory.getLogger(MediaService.class);
    private static final DateTimeFormatter YEAR_MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyy/MM")
            .withZone(ZoneOffset.UTC);

    private final ReferenceImageRepository referenceImageRepository;
    private final MinioStorageService minioStorageService;
    private final ImageSanitizer imageSanitizer;
    private final StorageProperties storageProperties;
    private final MediaMapper mediaMapper;
    private final OutboxWriter outboxWriter;

    public MediaService(
            ReferenceImageRepository referenceImageRepository,
            MinioStorageService minioStorageService,
            ImageSanitizer imageSanitizer,
            StorageProperties storageProperties,
            MediaMapper mediaMapper,
            OutboxWriter outboxWriter
    ) {
        this.referenceImageRepository = referenceImageRepository;
        this.minioStorageService = minioStorageService;
        this.imageSanitizer = imageSanitizer;
        this.storageProperties = storageProperties;
        this.mediaMapper = mediaMapper;
        this.outboxWriter = outboxWriter;
    }

    @Value("${locator.kafka.topics.reference-image-uploaded:locator.media.reference-uploaded.v1}")
    private String referenceImageUploadedTopic;

    @Transactional
    public UploadUrlResponse createUploadUrl(LocatorUserPrincipal principal, CreateUploadUrlRequest request) {
        imageSanitizer.validateDeclaredContentType(request.contentType());
        if (request.fileSizeBytes() <= 0 || request.fileSizeBytes() > storageProperties.maxFileSizeBytes()) {
            throw LocatorException.badRequest(
                    "MEDIA_FILE_TOO_LARGE",
                    "fileSizeBytes must be between 1 and " + storageProperties.maxFileSizeBytes()
            );
        }

        MediaCategory category = request.category() != null ? request.category() : MediaCategory.ENTRANCE;
        UUID mediaId = UUID.randomUUID();
        String ext = extensionForContentType(request.contentType());
        String datePath = YEAR_MONTH_FORMAT.format(Instant.now());
        String storageKey = "media/" + category.name().toLowerCase() + "/" + datePath + "/" + mediaId + "." + ext;

        Instant expiresAt = Instant.now().plus(storageProperties.retentionDays(), ChronoUnit.DAYS);
        ReferenceImageEntity entity = new ReferenceImageEntity(
                mediaId,
                principal.userId(),
                category,
                request.destinationId(),
                request.entranceId(),
                request.handoverPointId(),
                storageKey,
                request.contentType(),
                request.fileSizeBytes(),
                normalizeDescription(request.description()),
                expiresAt
        );
        referenceImageRepository.save(entity);

        MinioStorageService.PresignedUrlResult presigned =
                minioStorageService.generateUploadUrl(storageKey, request.contentType());

        return new UploadUrlResponse(
                mediaId,
                category,
                presigned.url(),
                storageKey,
                presigned.expiresAt()
        );
    }

    @Transactional
    public MediaMetadataResponse confirmUpload(LocatorUserPrincipal principal, UUID mediaId) {
        ReferenceImageEntity entity = findEntityOrThrow(mediaId);
        ensureCanManage(principal, entity);

        if (entity.getUploadStatus() == MediaUploadStatus.DELETED) {
            throw LocatorException.conflict("MEDIA_DELETED", "Media object has been deleted");
        }
        if (entity.getUploadStatus() == MediaUploadStatus.CONFIRMED) {
            return buildMetadataWithUrls(entity);
        }

        byte[] rawBytes = minioStorageService.getObjectBytes(entity.getStorageKey());
        ImageSanitizer.SanitizedImage sanitized = imageSanitizer.sanitize(
                rawBytes,
                entity.getContentType(),
                storageProperties.maxFileSizeBytes()
        );

        minioStorageService.putObjectBytes(
                entity.getStorageKey(),
                sanitized.detectedContentType(),
                sanitized.sanitizedBytes()
        );

        String thumbnailKey = null;
        if (sanitized.thumbnailBytes() != null) {
            String ext = extensionForContentType(sanitized.detectedContentType());
            thumbnailKey = "thumbnails/" + entity.getId() + "." + ext;
            minioStorageService.putObjectBytes(
                    thumbnailKey,
                    sanitized.detectedContentType(),
                    sanitized.thumbnailBytes()
            );
        }

        entity.setThumbnailStorageKey(thumbnailKey);
        entity.setFileSizeBytes(sanitized.sanitizedBytes().length);
        entity.setSha256Checksum(sanitized.sha256Hex());
        entity.setUploadStatus(MediaUploadStatus.CONFIRMED);
        ReferenceImageEntity saved = referenceImageRepository.save(entity);

        ReferenceImageUploadedPayload payload = new ReferenceImageUploadedPayload(
                saved.getId(),
                saved.getOwnerId(),
                saved.getDestinationId(),
                saved.getEntranceId(),
                saved.getHandoverPointId(),
                saved.getStorageKey(),
                saved.getContentType(),
                Instant.now()
        );
        outboxWriter.enqueue(
                "ReferenceImage",
                saved.getId(),
                "ReferenceImageUploaded",
                1,
                referenceImageUploadedTopic,
                payload
        );

        log.info("Confirmed media {} (category={}, size={}, sha256={})",
                saved.getId(), saved.getCategory(), saved.getFileSizeBytes(), saved.getSha256Checksum());
        return buildMetadataWithUrls(saved);
    }

    @Transactional(readOnly = true)
    public SignedUrlResponse getSignedDownloadUrls(LocatorUserPrincipal principal, UUID mediaId) {
        ReferenceImageEntity entity = findEntityOrThrow(mediaId);
        ensureCanRead(principal, entity);
        if (entity.getUploadStatus() != MediaUploadStatus.CONFIRMED) {
            throw LocatorException.badRequest("MEDIA_NOT_CONFIRMED", "Media upload has not been confirmed yet");
        }
        MinioStorageService.PresignedUrlResult primary = minioStorageService.generateDownloadUrl(entity.getStorageKey());
        String thumbnailUrl = entity.getThumbnailStorageKey() != null
                ? minioStorageService.generateDownloadUrl(entity.getThumbnailStorageKey()).url()
                : null;
        return mediaMapper.toSignedUrlResponse(entity, primary.url(), thumbnailUrl, primary.expiresAt());
    }

    @Transactional(readOnly = true)
    public MediaMetadataResponse getMetadata(LocatorUserPrincipal principal, UUID mediaId) {
        ReferenceImageEntity entity = findEntityOrThrow(mediaId);
        ensureCanRead(principal, entity);
        return buildMetadataWithUrls(entity);
    }

    @Transactional(readOnly = true)
    public List<MediaMetadataResponse> listByDestination(LocatorUserPrincipal principal, UUID destinationId) {
        return referenceImageRepository
                .findByDestinationIdAndUploadStatusOrderByCreatedAtDesc(destinationId, MediaUploadStatus.CONFIRMED)
                .stream()
                .filter(entity -> canReadConfirmed(principal, entity))
                .map(this::buildMetadataWithUrls)
                .toList();
    }

    @Transactional
    public void deleteMedia(LocatorUserPrincipal principal, UUID mediaId) {
        ReferenceImageEntity entity = findEntityOrThrow(mediaId);
        ensureCanManage(principal, entity);
        if (entity.getUploadStatus() == MediaUploadStatus.DELETED) {
            return;
        }
        entity.setUploadStatus(MediaUploadStatus.DELETED);
        referenceImageRepository.save(entity);
        minioStorageService.deleteObjectQuietly(entity.getStorageKey());
        minioStorageService.deleteObjectQuietly(entity.getThumbnailStorageKey());
    }

    @Transactional(readOnly = true)
    public InternalMediaDownloadInfo getDownloadUrlForInternalGrpc(UUID mediaId) {
        ReferenceImageEntity entity = findEntityOrThrow(mediaId);
        if (entity.getUploadStatus() != MediaUploadStatus.CONFIRMED) {
            throw LocatorException.badRequest("MEDIA_NOT_CONFIRMED", "Media upload has not been confirmed");
        }
        MinioStorageService.PresignedUrlResult primary = minioStorageService.generateInternalDownloadUrl(entity.getStorageKey());
        return new InternalMediaDownloadInfo(
                entity.getId(),
                entity.getStorageKey(),
                primary.url(),
                entity.getContentType(),
                entity.getFileSizeBytes(),
                primary.expiresAt(),
                entity.getDescription()
        );
    }

    public record InternalMediaDownloadInfo(
            UUID mediaId,
            String storageKey,
            String downloadUrl,
            String contentType,
            long fileSizeBytes,
            Instant expiresAt,
            String description
    ) {}

    private MediaMetadataResponse buildMetadataWithUrls(ReferenceImageEntity entity) {
        if (entity.getUploadStatus() != MediaUploadStatus.CONFIRMED) {
            return mediaMapper.toMetadataResponse(entity, null, null, null);
        }
        MinioStorageService.PresignedUrlResult primary = minioStorageService.generateDownloadUrl(entity.getStorageKey());
        String thumbnailUrl = entity.getThumbnailStorageKey() != null
                ? minioStorageService.generateDownloadUrl(entity.getThumbnailStorageKey()).url()
                : null;
        return mediaMapper.toMetadataResponse(entity, primary.url(), thumbnailUrl, primary.expiresAt());
    }

    private ReferenceImageEntity findEntityOrThrow(UUID mediaId) {
        return referenceImageRepository.findById(mediaId)
                .orElseThrow(() -> LocatorException.notFound("MEDIA_NOT_FOUND", "Media record not found: " + mediaId));
    }

    private void ensureCanManage(LocatorUserPrincipal principal, ReferenceImageEntity entity) {
        if (principal.isAdmin() || entity.getOwnerId().equals(principal.userId())) {
            return;
        }
        throw LocatorException.forbidden("MEDIA_FORBIDDEN", "You do not have permission to manage this media item");
    }

    private void ensureCanRead(LocatorUserPrincipal principal, ReferenceImageEntity entity) {
        if (entity.getUploadStatus() == MediaUploadStatus.DELETED) {
            throw LocatorException.notFound("MEDIA_NOT_FOUND", "Media record has been deleted: " + entity.getId());
        }
        if (entity.getUploadStatus() == MediaUploadStatus.PENDING_UPLOAD) {
            ensureCanManage(principal, entity);
            return;
        }
        if (!canReadConfirmed(principal, entity)) {
            throw LocatorException.forbidden("MEDIA_FORBIDDEN", "You do not have permission to read this media item");
        }
    }

    private boolean canReadConfirmed(LocatorUserPrincipal principal, ReferenceImageEntity entity) {
        return principal.isAdmin()
                || principal.isDeliveryPartner()
                || entity.getOwnerId().equals(principal.userId());
    }

    private String extensionForContentType(String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> throw LocatorException.badRequest("MEDIA_UNSUPPORTED_TYPE", "Unsupported media content type");
        };
    }

    private String normalizeDescription(String description) {
        if (description == null) {
            return null;
        }
        String trimmed = description.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
