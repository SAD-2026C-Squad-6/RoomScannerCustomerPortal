package com.roomscanner.cp.account.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.roomscanner.cp.account.dto.ProfileData.Upload;
import com.roomscanner.cp.shared.error.ApiException;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class AvatarProcessorTest {
    private final AvatarProcessor image = new AvatarProcessor();

    @Test
    void legacyJpegTypesAndCameraPaddingAreAcceptedOnlyAfterDecoding() throws Exception {
        var tiny = new BufferedImage(10, 12, BufferedImage.TYPE_INT_RGB);
        byte[] jpeg = encode(tiny, "jpg");
        byte[] padded = java.util.Arrays.copyOf(jpeg, jpeg.length + 12);
        for (var type : new String[]{"image/jpeg", "image/jpg", "image/pjpeg"}) {
            assertThat(image.jpeg(new Upload("photo.jpg", type, padded)))
                    .isEqualTo(image.jpeg(new Upload("photo.jpg", "image/jpeg", jpeg)));
            reject("photo.jpg", type, encode(tiny, "png"), "UNSUPPORTED_FILE_TYPE");
            reject("photo.jpg", type, java.util.Arrays.copyOf(jpeg, jpeg.length - 2), "INVALID_IMAGE");
        }
    }

    @Test
    void rejectsTooManyPixelsEvenWhenBothSidesAreUnder8192() throws Exception {
        // A complete one-bit PNG stays under 5 MiB and exceeds only the decoded pixel limit.
        byte[] png = encode(new BufferedImage(4001, 4000, BufferedImage.TYPE_BYTE_BINARY), "png");
        assertThat(png.length).isLessThan(5242880);
        reject("large.png", "image/png", png, "INVALID_IMAGE");
    }

    @Test
    void busyDecoderRejectsImmediatelyAndFailedDecodesReleaseTheSlot() throws Exception {
        var slots = new java.util.concurrent.Semaphore(0);
        var bounded = new AvatarProcessor(slots);
        var invalid = new Upload("test.png", "image/png", new byte[1]);
        assertThatThrownBy(() -> bounded.jpeg(invalid)).isInstanceOfSatisfying(ApiException.class, ex -> {
            assertThat(ex.status().value()).isEqualTo(503);
            assertThat(ex.headers().getFirst("Retry-After")).isEqualTo("1");
        });
        assertThat(slots.availablePermits()).isZero();
        slots.release();
        assertThatThrownBy(() -> bounded.jpeg(invalid)).isInstanceOf(ApiException.class);
        assertThat(slots.availablePermits()).isOne();
        bounded.jpeg(new Upload("photo.png", "image/png",
                encode(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png")));
        assertThat(slots.availablePermits()).isOne();
    }

    @Test
    void handlesGenericMimeAndCropsTheCentreWithoutStretching() throws Exception {
        var source = new BufferedImage(30, 10, BufferedImage.TYPE_INT_RGB);
        var g = source.createGraphics();
        g.setColor(Color.GREEN);
        g.fillRect(10, 0, 10, 10);
        g.dispose();
        var result = image.jpeg(new Upload("camera.PNG", "application/octet-stream", encode(source, "png")));
        assertThat(result[0]).isEqualTo((byte) 0xff);
        var saved = ImageIO.read(new ByteArrayInputStream(result));
        assertThat(saved.getWidth()).isEqualTo(256);
        assertThat(saved.getHeight()).isEqualTo(256);
        assertThat(new Color(saved.getRGB(30, 80)).getGreen()).isGreaterThan(235);
    }

    @Test
    void rejectsMismatchesTruncationInvalidSizeAndAnimation() throws Exception {
        var tiny = new BufferedImage(6, 4, BufferedImage.TYPE_INT_RGB);
        var png = encode(tiny, "png");
        reject("blob", "image/png", png, "UNSUPPORTED_FILE_TYPE");
        reject("name.jpg", "image/jpeg", png, "UNSUPPORTED_FILE_TYPE");
        reject("name.png", "image/jpeg", png, "UNSUPPORTED_FILE_TYPE");
        reject("name.svg", "image/svg+xml", png, "UNSUPPORTED_FILE_TYPE");
        reject("name.png", "image/png", new byte[2], "INVALID_IMAGE");
        reject("name.png", "image/png", new byte[5242881], "FILE_TOO_LARGE");
        byte[] jpeg = encode(tiny, "jpg");
        reject("camera.jpg", "image/jpeg", java.util.Arrays.copyOf(jpeg, jpeg.length - 2), "INVALID_IMAGE");
        var animation = ByteBuffer.allocate(png.length + 20);
        animation.put(png, 0, 33).putInt(8).putInt(0x6163544c).putInt(2).putInt(0);
        CRC32 crc = new CRC32();
        crc.update(animation.array(), 37, 12);
        animation.putInt((int) crc.getValue()).put(png, 33, png.length - 33);
        reject("animated.png", "image/png", animation.array(), "INVALID_IMAGE");
        reject("wide.png", "image/png",
                encode(new BufferedImage(8193, 2, BufferedImage.TYPE_INT_RGB), "png"), "INVALID_IMAGE");
    }

    @Test
    void distinguishesUnsupportedFormatsFromCorruptImageDataWithGenericMime() throws Exception {
        var gif = encode(new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB), "gif");
        var webp = java.util.Base64.getDecoder().decode("UklGRiIAAABXRUJQVlA4IBYAAAAwAQCdASoBAAEADsD+JaQAA3AAAAAA");
        var svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"/>";
        for (byte[] bytes : new byte[][]{gif, webp, svg.getBytes(StandardCharsets.UTF_8),
                svg.getBytes(StandardCharsets.UTF_16), svg.getBytes(StandardCharsets.UTF_16LE)}) {
            reject("renamed.jpg", "application/octet-stream", bytes, "UNSUPPORTED_FILE_TYPE");
            reject("renamed.png", null, bytes, "UNSUPPORTED_FILE_TYPE");
        }
        reject("broken.png", null, new byte[]{1, 2, 3}, "INVALID_IMAGE");
    }

    @Test
    void jpegOrientationSixRotatesLeftHalfToTop() throws Exception {
        var source = new BufferedImage(40, 40, BufferedImage.TYPE_INT_RGB);
        var g = source.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, 20, 40);
        g.dispose();
        var original = encode(source, "jpg");
        byte[] exif = java.util.HexFormat.of().parseHex(
                "ffe100224578696600004d4d002a00000008000101120003000000010006000000000000");
        var oriented = ByteBuffer.allocate(original.length + exif.length)
                .put(original, 0, 2).put(exif).put(original, 2, original.length - 2).array();
        var result = image.jpeg(new Upload("camera.jpeg", null, oriented));
        var saved = ImageIO.read(new ByteArrayInputStream(result));
        assertThat(new Color(saved.getRGB(198, 40)).getRed()).isGreaterThan(210);
        assertThat(new Color(saved.getRGB(40, 198)).getRed()).isLessThan(30);
    }

    private void reject(String filename, String type, byte[] data, String code) {
        assertThatThrownBy(() -> image.jpeg(new Upload(filename, type, data)))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.code()).isEqualTo(code));
    }

    private byte[] encode(BufferedImage source, String type) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(source, type, out);
        return out.toByteArray();
    }
}
