package com.locator.media.storage;

import com.locator.common.error.LocatorException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * MinIO / S3-compatible object storage adapter for presigned URLs, validation reads,
 * sanitized re-uploads, thumbnail storage, and object deletion.
 */
@Service
public class MinioStorageService {

    private static final Logger log = LoggerFactory.getLogger(MinioStorageService.class);

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final S3Presigner internalS3Presigner;
    private final StorageProperties storageProperties;
    private final AtomicBoolean bucketChecked = new AtomicBoolean(false);

    public MinioStorageService(
            S3Client s3Client,
            S3Presigner s3Presigner,
            StorageProperties storageProperties
    ) {
        this(s3Client, s3Presigner, s3Presigner, storageProperties);
    }

    @Autowired
    public MinioStorageService(
            S3Client s3Client,
            S3Presigner s3Presigner,
            @Qualifier("internalS3Presigner") S3Presigner internalS3Presigner,
            StorageProperties storageProperties
    ) {
        this.s3Client = s3Client;
        this.s3Presigner = s3Presigner;
        this.internalS3Presigner = internalS3Presigner;
        this.storageProperties = storageProperties;
    }

    public record PresignedUrlResult(String url, Instant expiresAt) {}

    public PresignedUrlResult generateUploadUrl(String storageKey, String contentType) {
        ensureBucketExists();
        Duration ttl = Duration.ofSeconds(storageProperties.presignTtlSeconds());
        Instant expiresAt = Instant.now().plus(ttl);
        PutObjectRequest putRequest = PutObjectRequest.builder()
                .bucket(storageProperties.bucket())
                .key(storageKey)
                .contentType(contentType)
                .build();
        PresignedPutObjectRequest presigned = s3Presigner.presignPutObject(
                PutObjectPresignRequest.builder()
                        .signatureDuration(ttl)
                        .putObjectRequest(putRequest)
                        .build()
        );
        return new PresignedUrlResult(presigned.url().toString(), expiresAt);
    }

    public PresignedUrlResult generateDownloadUrl(String storageKey) {
        return generateDownloadUrlWithPresigner(s3Presigner, storageKey);
    }

    public PresignedUrlResult generateInternalDownloadUrl(String storageKey) {
        return generateDownloadUrlWithPresigner(internalS3Presigner, storageKey);
    }

    private PresignedUrlResult generateDownloadUrlWithPresigner(S3Presigner presigner, String storageKey) {
        Duration ttl = Duration.ofSeconds(storageProperties.presignTtlSeconds());
        Instant expiresAt = Instant.now().plus(ttl);
        GetObjectRequest getRequest = GetObjectRequest.builder()
                .bucket(storageProperties.bucket())
                .key(storageKey)
                .build();
        PresignedGetObjectRequest presigned = presigner.presignGetObject(
                GetObjectPresignRequest.builder()
                        .signatureDuration(ttl)
                        .getObjectRequest(getRequest)
                        .build()
        );
        return new PresignedUrlResult(presigned.url().toString(), expiresAt);
    }

    public byte[] getObjectBytes(String storageKey) {
        try {
            HeadObjectResponse head = s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(storageProperties.bucket())
                    .key(storageKey)
                    .build());
            long contentLength = head.contentLength() != null ? head.contentLength() : 0L;
            if (contentLength > storageProperties.maxFileSizeBytes()) {
                throw LocatorException.badRequest(
                        "MEDIA_FILE_TOO_LARGE",
                        "Uploaded object exceeds max allowed size of " + storageProperties.maxFileSizeBytes() + " bytes"
                );
            }
            ResponseBytes<GetObjectResponse> response = s3Client.getObjectAsBytes(GetObjectRequest.builder()
                    .bucket(storageProperties.bucket())
                    .key(storageKey)
                    .build());
            return response.asByteArray();
        } catch (NoSuchKeyException ex) {
            throw LocatorException.badRequest(
                    "MEDIA_OBJECT_NOT_UPLOADED",
                    "No uploaded object found in storage for key " + storageKey
            );
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                throw LocatorException.badRequest(
                        "MEDIA_OBJECT_NOT_UPLOADED",
                        "No uploaded object found in storage for key " + storageKey
                );
            }
            throw LocatorException.badGateway("MEDIA_STORAGE_READ_FAILED", "Failed to read object from storage", ex);
        }
    }

    public void putObjectBytes(String storageKey, String contentType, byte[] bytes) {
        ensureBucketExists();
        try {
            s3Client.putObject(
                    PutObjectRequest.builder()
                            .bucket(storageProperties.bucket())
                            .key(storageKey)
                            .contentType(contentType)
                            .contentLength((long) bytes.length)
                            .build(),
                    RequestBody.fromBytes(bytes)
            );
        } catch (S3Exception ex) {
            throw LocatorException.badGateway("MEDIA_STORAGE_WRITE_FAILED", "Failed to store object in storage", ex);
        }
    }

    public void deleteObjectQuietly(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            return;
        }
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(storageProperties.bucket())
                    .key(storageKey)
                    .build());
        } catch (S3Exception ex) {
            log.warn("Failed to delete storage object {}: {}", storageKey, ex.getMessage());
        }
    }

    public void ensureBucketExists() {
        if (bucketChecked.get()) {
            return;
        }
        String bucket = storageProperties.bucket();
        try {
            s3Client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
            bucketChecked.set(true);
        } catch (NoSuchBucketException ex) {
            createBucket(bucket);
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                createBucket(bucket);
            } else {
                throw LocatorException.badGateway("MEDIA_BUCKET_ERROR", "Unable to verify object storage bucket", ex);
            }
        }
    }

    private void createBucket(String bucket) {
        try {
            s3Client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
            bucketChecked.set(true);
            log.info("Created object storage bucket {}", bucket);
        } catch (S3Exception ex) {
            if (ex.statusCode() == 409) {
                bucketChecked.set(true);
                return;
            }
            throw LocatorException.badGateway("MEDIA_BUCKET_CREATE_FAILED", "Failed to create object storage bucket", ex);
        }
    }
}
