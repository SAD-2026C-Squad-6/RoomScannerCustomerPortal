package com.roomscanner.cp.account.service;

import com.drew.imaging.FileType;
import com.drew.imaging.FileTypeDetector;
import com.drew.imaging.jpeg.JpegMetadataReader;
import com.drew.metadata.exif.ExifIFD0Directory;
import com.drew.metadata.exif.ExifReader;
import com.drew.lang.ByteArrayReader;
import com.drew.metadata.Metadata;
import com.roomscanner.cp.account.dto.ProfileData.Upload;
import com.roomscanner.cp.shared.error.ApiException;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import javax.imageio.IIOImage;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
class AvatarProcessor {
    private static final int SIZE = 256;
    private static final byte[] PNG = {(byte) 137, 80, 78, 71, 13, 10, 26, 10};

    // Keep decoded pixels bounded per application instance. Never queue a backlog of multipart bodies.
    private final Semaphore slots;

    AvatarProcessor() {
        this(new Semaphore(2));
    }

    AvatarProcessor(Semaphore slots) {
        this.slots = slots;
    }

    byte[] jpeg(Upload upload) {
        if (!slots.tryAcquire()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PROFILE_DEPENDENCY_UNAVAILABLE",
                    "Image processing is busy. Please try again shortly.").retryAfter(java.time.Duration.ofSeconds(1));
        }
        try {
            return decode(upload);
        } finally {
            slots.release();
        }
    }

    private byte[] decode(Upload upload) {
        byte[] input = upload.bytes();
        if (input.length > 5 * 1024 * 1024) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE", "Maximum file size is 5 MiB.");
        }
        String type = upload.contentType() == null ? "" : upload.contentType().toLowerCase(Locale.ROOT);
        String name = upload.name().toLowerCase(Locale.ROOT);
        boolean png = name.endsWith(".png");
        if (!png && !name.endsWith(".jpg") && !name.endsWith(".jpeg")) throw unsupported();
        boolean generic = type.isEmpty() || type.equals("application/octet-stream");
        boolean matches = png ? type.equals("image/png") : Set.of("image/jpeg", "image/jpg", "image/pjpeg").contains(type);
        if (!generic && !matches) throw unsupported();
        boolean pngBytes = input.length >= 8 && Arrays.equals(input, 0, 8, PNG, 0, 8);
        boolean jpgBytes = input.length >= 2 && input[0] == -1 && input[1] == -40;
        if (!pngBytes && !jpgBytes) throw formatError(input);
        if (png != pngBytes) throw unsupported();

        try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(input))) {
            var reader = ImageIO.getImageReadersByFormatName(png ? "png" : "jpeg").next();
            try {
                reader.setInput(stream, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if (w < 1 || h < 1 || Math.max(w, h) > 8192 || (long) w * h > 16_000_000) throw invalid();
                int orientation = orientation(input, png);
                reader.addIIOReadWarningListener((r, warning) -> { throw invalid(); });
                var image = reader.read(0);
                return crop(image, orientation);
            } finally {
                reader.dispose();
            }
        } catch (Exception malformed) {
            throw invalid();
        }
    }

    // This only selects an error for rejected files. Never parse SVG or decode an unsupported format.
    private ApiException formatError(byte[] bytes) {
        try {
            var type = FileTypeDetector.detectFileType(new ByteArrayInputStream(bytes));
            if (type != FileType.Unknown && type != FileType.Png && type != FileType.Jpeg) return unsupported();
        } catch (IOException malformed) {
            return invalid();
        }
        for (var charset : List.of(StandardCharsets.UTF_8, StandardCharsets.UTF_16BE, StandardCharsets.UTF_16LE)) {
            String prefix = new String(bytes, 0, Math.min(bytes.length, 1024), charset);
            if (prefix.contains("<svg")) return unsupported();
        }
        return invalid();
    }

    private int orientation(byte[] bytes, boolean png) throws Exception {
        Metadata metadata;
        if (png) {
            metadata = pngMetadata(bytes);
        } else {
            // ImageIO reports a missing end marker through the warning listener. Trailing camera
            // padding after a complete JPEG is discarded when we write the new image.
            metadata = JpegMetadataReader.readMetadata(new ByteArrayInputStream(bytes));
        }
        var exif = metadata.getFirstDirectoryOfType(ExifIFD0Directory.class);
        Integer value = exif == null ? null : exif.getInteger(ExifIFD0Directory.TAG_ORIENTATION);
        return value == null ? 1 : value;
    }

    // ImageIO reads the first frame of APNG. Reject animation and invalid chunks before decoding pixels.
    private Metadata pngMetadata(byte[] bytes) {
        var metadata = new Metadata();
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        buffer.position(PNG.length);
        while (buffer.remaining() >= 12) {
            int size = buffer.getInt();
            int offset = buffer.position();
            if (size < 0 || size > buffer.remaining() - 8) throw invalid();
            int type = buffer.getInt();
            CRC32 crc = new CRC32();
            crc.update(bytes, offset, size + 4);
            buffer.position(offset + 4 + size);
            if ((int) crc.getValue() != buffer.getInt()) throw invalid();
            switch (type) {
                case 0x6163544c, 0x6663544c, 0x66644154 -> throw invalid(); // acTL, fcTL, fdAT
                case 0x65584966 -> { // eXIf
                    byte[] tiff = Arrays.copyOfRange(bytes, offset + 4, offset + size + 4);
                    new ExifReader().extract(new ByteArrayReader(tiff), metadata);
                }
                case 0x49454e44 -> { // IEND
                    if (size != 0 || buffer.hasRemaining()) throw invalid();
                    return metadata;
                }
                default -> { }
            }
        }
        throw invalid();
    }

    private byte[] crop(BufferedImage image, int orientation) throws IOException {
        var target = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        var g = target.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, SIZE, SIZE);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.translate(SIZE / 2, SIZE / 2);
            switch (orientation) {
                case 2 -> g.scale(-1, 1);
                case 3 -> g.rotate(Math.PI);
                case 4 -> g.scale(1, -1);
                case 5 -> { g.rotate(Math.PI / 2); g.scale(1, -1); }
                case 6 -> g.rotate(Math.PI / 2);
                case 7 -> { g.rotate(Math.PI / 2); g.scale(-1, 1); }
                case 8 -> g.rotate(-Math.PI / 2);
                default -> { }
            }
            int width = image.getWidth();
            int height = image.getHeight();
            double scale = (double) SIZE / Math.min(width, height);
            g.scale(scale, scale);
            g.translate(-width / 2.0, -height / 2.0);
            g.drawImage(image, 0, 0, null);
        } finally {
            g.dispose();
        }
        var out = new ByteArrayOutputStream();
        var writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (var stream = new MemoryCacheImageOutputStream(out)) {
            writer.setOutput(stream);
            var params = writer.getDefaultWriteParam();
            params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            params.setCompressionQuality(0.85f);
            writer.write(null, new IIOImage(target, null, null), params);
        } finally {
            writer.dispose();
        }
        if (out.size() > 262144) throw invalid();
        return out.toByteArray();
    }

    private static ApiException unsupported() {
        return new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_FILE_TYPE", "Use JPEG or PNG.");
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_IMAGE", "Invalid or unsupported image data.");
    }
}
