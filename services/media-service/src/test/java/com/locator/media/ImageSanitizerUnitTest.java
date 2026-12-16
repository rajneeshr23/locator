package com.locator.media;

import com.locator.common.error.LocatorException;
import com.locator.media.storage.ImageSanitizer;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImageSanitizerUnitTest {

    private final ImageSanitizer sanitizer = new ImageSanitizer();

    @Test
    void detectsAndSanitizesJpegWithThumbnailAndSha256() throws Exception {
        byte[] jpeg = createSampleRasterImage("jpg", 800, 400);

        ImageSanitizer.SanitizedImage result = sanitizer.sanitize(jpeg, "image/jpeg", 10_485_760L);

        assertThat(result.detectedContentType()).isEqualTo("image/jpeg");
        assertThat(result.widthPx()).isEqualTo(800);
        assertThat(result.heightPx()).isEqualTo(400);
        assertThat(result.thumbnailBytes()).isNotNull();
        BufferedImage thumb = ImageIO.read(new java.io.ByteArrayInputStream(result.thumbnailBytes()));
        assertThat(thumb.getWidth()).isEqualTo(320);
        assertThat(thumb.getHeight()).isEqualTo(160);
        assertThat(result.sha256Hex()).hasSize(64);
    }

    @Test
    void rejectsSpoofedMagicBytesForDeclaredJpeg() {
        byte[] fakeText = "not-really-a-jpeg-file".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> sanitizer.sanitize(fakeText, "image/jpeg", 10_485_760L))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("magic bytes");
    }

    @Test
    void stripsExifAndXmpChunksFromWebpPayload() {
        byte[] webpWithExif = buildMinimalWebpWithExif();

        ImageSanitizer.SanitizedImage result = sanitizer.sanitize(webpWithExif, "image/webp", 10_485_760L);

        assertThat(result.detectedContentType()).isEqualTo("image/webp");
        assertThat(new String(result.sanitizedBytes(), StandardCharsets.US_ASCII)).doesNotContain("EXIF");
        assertThat(new String(result.sanitizedBytes(), StandardCharsets.US_ASCII)).contains("VP8 ");
        assertThat(result.sha256Hex()).hasSize(64);
    }

    @Test
    void rejectsObjectsOverConfiguredMaxSize() throws Exception {
        byte[] png = createSampleRasterImage("png", 64, 64);

        assertThatThrownBy(() -> sanitizer.sanitize(png, "image/png", 100L))
                .isInstanceOf(LocatorException.class)
                .hasMessageContaining("maximum allowed size");
    }

    private byte[] createSampleRasterImage(String format, int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(new Color(45, 110, 180));
        g.fillRect(0, 0, width, height);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, format, out);
        return out.toByteArray();
    }

    private byte[] buildMinimalWebpWithExif() {
        byte[] vp8Payload = new byte[] { 0x10, 0x20, 0x30, 0x40 };
        byte[] exifPayload = "GPS_COORDINATE_SECRET".getBytes(StandardCharsets.US_ASCII);
        int exifPadded = exifPayload.length + (exifPayload.length % 2);
        int bodySize = 4 + (8 + vp8Payload.length) + (8 + exifPadded);
        ByteBuffer buf = ByteBuffer.allocate(8 + bodySize).order(ByteOrder.LITTLE_ENDIAN);
        buf.put("RIFF".getBytes(StandardCharsets.US_ASCII));
        buf.putInt(bodySize);
        buf.put("WEBP".getBytes(StandardCharsets.US_ASCII));
        buf.put("VP8 ".getBytes(StandardCharsets.US_ASCII));
        buf.putInt(vp8Payload.length);
        buf.put(vp8Payload);
        buf.put("EXIF".getBytes(StandardCharsets.US_ASCII));
        buf.putInt(exifPayload.length);
        buf.put(exifPayload);
        if (exifPayload.length % 2 == 1) {
            buf.put((byte) 0);
        }
        return buf.array();
    }
}
