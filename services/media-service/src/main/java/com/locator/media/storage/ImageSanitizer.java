package com.locator.media.storage;

import com.locator.common.error.LocatorException;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;

/**
 * Validates uploaded image magic bytes, strips EXIF/XMP metadata, generates 320px thumbnails
 * for raster formats supported by JDK ImageIO, and computes SHA-256 checksums.
 */
@Component
public class ImageSanitizer {

    public static final int THUMBNAIL_MAX_DIMENSION = 320;
    private static final Set<String> SUPPORTED_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    public record SanitizedImage(
            String detectedContentType,
            byte[] sanitizedBytes,
            byte[] thumbnailBytes,
            String sha256Hex,
            Integer widthPx,
            Integer heightPx
    ) {}

    public void validateDeclaredContentType(String contentType) {
        if (contentType == null || !SUPPORTED_TYPES.contains(contentType)) {
            throw LocatorException.badRequest(
                    "MEDIA_UNSUPPORTED_TYPE",
                    "Content type must be one of image/jpeg, image/png, image/webp"
            );
        }
    }

    public SanitizedImage sanitize(byte[] rawBytes, String declaredContentType, long maxFileSizeBytes) {
        validateDeclaredContentType(declaredContentType);
        if (rawBytes == null || rawBytes.length == 0) {
            throw LocatorException.badRequest("MEDIA_EMPTY_OBJECT", "Uploaded media object is empty");
        }
        if (rawBytes.length > maxFileSizeBytes) {
            throw LocatorException.badRequest(
                    "MEDIA_FILE_TOO_LARGE",
                    "Uploaded file exceeds maximum allowed size of " + maxFileSizeBytes + " bytes"
            );
        }

        String detected = detectMimeType(rawBytes);
        if (detected == null || !detected.equals(declaredContentType)) {
            throw LocatorException.badRequest(
                    "MEDIA_MAGIC_MISMATCH",
                    "Uploaded object magic bytes do not match declared content type " + declaredContentType
            );
        }

        if ("image/webp".equals(detected)) {
            byte[] strippedWebp = stripWebpMetadataChunks(rawBytes);
            return new SanitizedImage(
                    detected,
                    strippedWebp,
                    null,
                    sha256Hex(strippedWebp),
                    null,
                    null
            );
        }

        BufferedImage decoded = decodeImage(rawBytes);
        String format = "image/jpeg".equals(detected) ? "jpg" : "png";
        BufferedImage normalized = normalizeColorModel(decoded, "jpg".equals(format));
        byte[] strippedBytes = encodeImage(normalized, format);
        BufferedImage thumbnail = scaleDown(normalized, THUMBNAIL_MAX_DIMENSION);
        byte[] thumbnailBytes = encodeImage(thumbnail, format);

        return new SanitizedImage(
                detected,
                strippedBytes,
                thumbnailBytes,
                sha256Hex(strippedBytes),
                normalized.getWidth(),
                normalized.getHeight()
        );
    }

    public String detectMimeType(byte[] data) {
        if (data.length >= 3
                && (data[0] & 0xFF) == 0xFF
                && (data[1] & 0xFF) == 0xD8
                && (data[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (data.length >= 8
                && (data[0] & 0xFF) == 0x89
                && data[1] == 0x50
                && data[2] == 0x4E
                && data[3] == 0x47
                && data[4] == 0x0D
                && data[5] == 0x0A
                && data[6] == 0x1A
                && data[7] == 0x0A) {
            return "image/png";
        }
        if (data.length >= 12
                && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    private BufferedImage decodeImage(byte[] rawBytes) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(rawBytes));
            if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
                throw LocatorException.badRequest("MEDIA_CORRUPT_IMAGE", "Uploaded image cannot be decoded");
            }
            return image;
        } catch (IOException ex) {
            throw LocatorException.badRequest("MEDIA_CORRUPT_IMAGE", "Failed to decode uploaded image");
        }
    }

    private BufferedImage normalizeColorModel(BufferedImage source, boolean opaqueRgb) {
        int targetType = opaqueRgb ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB;
        BufferedImage copy = new BufferedImage(source.getWidth(), source.getHeight(), targetType);
        Graphics2D graphics = copy.createGraphics();
        try {
            graphics.drawImage(source, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return copy;
    }

    private BufferedImage scaleDown(BufferedImage source, int maxDimension) {
        int width = source.getWidth();
        int height = source.getHeight();
        if (width <= maxDimension && height <= maxDimension) {
            return source;
        }
        double ratio = Math.min((double) maxDimension / width, (double) maxDimension / height);
        int targetWidth = Math.max(1, (int) Math.round(width * ratio));
        int targetHeight = Math.max(1, (int) Math.round(height * ratio));
        int type = source.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        BufferedImage scaled = new BufferedImage(targetWidth, targetHeight, type);
        Graphics2D graphics = scaled.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null);
        } finally {
            graphics.dispose();
        }
        return scaled;
    }

    private byte[] encodeImage(BufferedImage image, String format) {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (!ImageIO.write(image, format, output)) {
                throw LocatorException.badRequest("MEDIA_ENCODE_FAILED", "No image encoder available for " + format);
            }
            return output.toByteArray();
        } catch (IOException ex) {
            throw LocatorException.badRequest("MEDIA_ENCODE_FAILED", "Failed to re-encode sanitized image");
        }
    }

    private byte[] stripWebpMetadataChunks(byte[] rawBytes) {
        if (rawBytes.length <= 12) {
            throw LocatorException.badRequest("MEDIA_CORRUPT_IMAGE", "WebP payload is truncated");
        }
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        int offset = 12;
        while (offset + 8 <= rawBytes.length) {
            String chunkId = new String(rawBytes, offset, 4, StandardCharsets.US_ASCII);
            int chunkSize = ByteBuffer.wrap(rawBytes, offset + 4, 4)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .getInt();
            if (chunkSize < 0) {
                throw LocatorException.badRequest("MEDIA_CORRUPT_IMAGE", "Invalid WebP chunk length");
            }
            int paddedSize = chunkSize + (chunkSize % 2);
            int nextOffset = offset + 8 + paddedSize;
            if (nextOffset > rawBytes.length || nextOffset < offset) {
                throw LocatorException.badRequest("MEDIA_CORRUPT_IMAGE", "WebP chunk exceeds payload bounds");
            }
            if (!"EXIF".equals(chunkId) && !"XMP ".equals(chunkId)) {
                byte[] chunkBytes = new byte[8 + paddedSize];
                System.arraycopy(rawBytes, offset, chunkBytes, 0, chunkBytes.length);
                if ("VP8X".equals(chunkId) && chunkBytes.length >= 9) {
                    // Clear EXIF (0x08) and XMP (0x04) metadata flags in VP8X header.
                    chunkBytes[8] = (byte) (chunkBytes[8] & ~0x0C);
                }
                body.writeBytes(chunkBytes);
            }
            offset = nextOffset;
        }
        byte[] chunkPayload = body.toByteArray();
        byte[] result = new byte[12 + chunkPayload.length];
        System.arraycopy(rawBytes, 0, result, 0, 12);
        ByteBuffer.wrap(result, 4, 4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putInt(4 + chunkPayload.length);
        System.arraycopy(chunkPayload, 0, result, 12, chunkPayload.length);
        return result;
    }

    public String sha256Hex(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
