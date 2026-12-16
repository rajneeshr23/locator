package com.locator.media;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.locator.common.error.LocatorException;
import com.locator.common.security.LocatorUserPrincipal;
import com.locator.media.domain.entity.ReferenceImageEntity;
import com.locator.media.domain.model.MediaCategory;
import com.locator.media.domain.model.MediaUploadStatus;
import com.locator.media.dto.request.CreateUploadUrlRequest;
import com.locator.media.dto.response.MediaMetadataResponse;
import com.locator.media.dto.response.UploadUrlResponse;
import com.locator.media.mapper.MediaMapper;
import com.locator.media.messaging.OutboxWriter;
import com.locator.media.repository.OutboxEventRepository;
import com.locator.media.repository.ReferenceImageRepository;
import com.locator.media.service.MediaService;
import com.locator.media.storage.ImageSanitizer;
import com.locator.media.storage.MinioStorageService;
import com.locator.media.storage.StorageProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MediaServiceUnitTest {

    @Mock
    private ReferenceImageRepository referenceImageRepository;

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private MinioStorageService minioStorageService;

    private MediaService mediaService;

    private final LocatorUserPrincipal customer = new LocatorUserPrincipal(
            UUID.randomUUID(), "customer@locator.test", "CUSTOMER"
    );
    private final LocatorUserPrincipal otherCustomer = new LocatorUserPrincipal(
            UUID.randomUUID(), "other@locator.test", "CUSTOMER"
    );

    @BeforeEach
    void setUp() {
        StorageProperties props = new StorageProperties(
                "http://localhost:9000",
                "http://localhost:9000",
                "minioadmin",
                "minioadmin",
                "locator-media",
                "ap-south-1",
                300,
                10_485_760L,
                90
        );
        OutboxWriter outboxWriter = new OutboxWriter(outboxEventRepository, new ObjectMapper().findAndRegisterModules());
        mediaService = new MediaService(
                referenceImageRepository,
                minioStorageService,
                new ImageSanitizer(),
                props,
                new MediaMapper(),
                outboxWriter
        );
        ReflectionTestUtils.setField(mediaService, "referenceImageUploadedTopic", "locator.media.reference-uploaded.v1");
    }

    @Test
    void createsPresignedUploadUrlAndSavesPendingMetadata() {
        when(referenceImageRepository.save(any(ReferenceImageEntity.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(minioStorageService.generateUploadUrl(any(), eq("image/png")))
                .thenReturn(new MinioStorageService.PresignedUrlResult("http://localhost:9000/signed-put", Instant.now().plusSeconds(300)));

        UUID destinationId = UUID.randomUUID();
        UploadUrlResponse response = mediaService.createUploadUrl(
                customer,
                new CreateUploadUrlRequest(
                        MediaCategory.HANDOVER_POINT,
                        destinationId,
                        null,
                        null,
                        "image/png",
                        2048,
                        "Gate security cabin"
                )
        );

        assertThat(response.category()).isEqualTo(MediaCategory.HANDOVER_POINT);
        assertThat(response.storageKey()).startsWith("media/handover_point/");
        assertThat(response.uploadUrl()).contains("signed-put");
        verify(referenceImageRepository).save(any(ReferenceImageEntity.class));
    }

    @Test
    void confirmsUploadSanitizesImageAndEnqueuesOutboxEvent() throws Exception {
        UUID mediaId = UUID.randomUUID();
        ReferenceImageEntity pending = new ReferenceImageEntity(
                mediaId,
                customer.userId(),
                MediaCategory.ENTRANCE,
                UUID.randomUUID(),
                null,
                null,
                "media/entrance/2026/12/" + mediaId + ".png",
                "image/png",
                1024,
                "Main gate",
                Instant.now().plusSeconds(3600)
        );

        BufferedImage img = new BufferedImage(480, 320, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream pngOut = new ByteArrayOutputStream();
        ImageIO.write(img, "png", pngOut);

        when(referenceImageRepository.findById(mediaId)).thenReturn(Optional.of(pending));
        when(minioStorageService.getObjectBytes(pending.getStorageKey())).thenReturn(pngOut.toByteArray());
        when(referenceImageRepository.save(any(ReferenceImageEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(minioStorageService.generateDownloadUrl(any()))
                .thenReturn(new MinioStorageService.PresignedUrlResult("http://localhost:9000/signed-get", Instant.now().plusSeconds(300)));

        MediaMetadataResponse confirmed = mediaService.confirmUpload(customer, mediaId);

        assertThat(confirmed.uploadStatus()).isEqualTo(MediaUploadStatus.CONFIRMED);
        assertThat(confirmed.thumbnailStorageKey()).isEqualTo("thumbnails/" + mediaId + ".png");
        assertThat(confirmed.sha256Checksum()).hasSize(64);
        verify(minioStorageService).putObjectBytes(eq(pending.getStorageKey()), eq("image/png"), any());
        verify(minioStorageService).putObjectBytes(eq("thumbnails/" + mediaId + ".png"), eq("image/png"), any());
        verify(outboxEventRepository).save(any());
    }

    @Test
    void forbidsAnotherCustomerFromConfirmingUpload() {
        UUID mediaId = UUID.randomUUID();
        ReferenceImageEntity pending = new ReferenceImageEntity(
                mediaId,
                customer.userId(),
                MediaCategory.DELIVERY_PROOF,
                UUID.randomUUID(),
                null,
                null,
                "media/delivery_proof/2026/12/" + mediaId + ".jpg",
                "image/jpeg",
                1024,
                null,
                Instant.now().plusSeconds(3600)
        );
        when(referenceImageRepository.findById(mediaId)).thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> mediaService.confirmUpload(otherCustomer, mediaId))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("permission");
    }
}
