package poly.asmjav203.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Validates and stores uploaded catalog package images outside the classpath so they are served immediately.
 */
@Service
public class ImageStorageService {
    public static final long MAX_IMAGE_BYTES = 2L * 1024L * 1024L;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".png", ".jpg", ".jpeg", ".webp");

    private final Path uploadDir;

    @Autowired
    public ImageStorageService(@Value("${app.upload.images-dir:uploads/images}") String imagesDir) {
        this(Path.of(imagesDir));
    }

    public ImageStorageService(Path uploadDir) {
        this.uploadDir = uploadDir.toAbsolutePath().normalize();
    }

    /**
     * Validates image size and magic-byte signature, returning the canonical file extension.
     */
    public String validatePackageImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidImageException("admin.catalog.package.image.required");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw new InvalidImageException("admin.catalog.package.image.tooLarge");
        }
        String originalExt = extractExtension(file.getOriginalFilename());
        if (!originalExt.isEmpty() && !ALLOWED_EXTENSIONS.contains(originalExt)) {
            throw new InvalidImageException("admin.catalog.package.image.invalidType");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException exception) {
            throw new InvalidImageException("admin.catalog.package.image.uploadFailed");
        }
        if (bytes.length > MAX_IMAGE_BYTES) {
            throw new InvalidImageException("admin.catalog.package.image.tooLarge");
        }
        return detectImageExtension(bytes);
    }

    /**
     * Validates and saves the uploaded image under the configured directory, returning its public `/images/uploads/...` URL.
     */
    public String storePackageImage(MultipartFile file) throws IOException {
        String extension = validatePackageImage(file);
        Files.createDirectories(uploadDir);
        String filename = UUID.randomUUID() + extension;
        Path target = uploadDir.resolve(filename).normalize();
        if (!target.startsWith(uploadDir)) {
            throw new InvalidImageException("admin.catalog.package.image.invalidType");
        }
        Files.write(target, file.getBytes());
        return "/images/uploads/" + filename;
    }

    private static String extractExtension(String filename) {
        if (filename == null) {
            return "";
        }
        String trimmed = filename.trim();
        int dotIndex = trimmed.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == trimmed.length() - 1) {
            return "";
        }
        return trimmed.substring(dotIndex).toLowerCase(Locale.ROOT);
    }

    private static String detectImageExtension(byte[] bytes) {
        if (isPng(bytes)) {
            return ".png";
        }
        if (isJpeg(bytes)) {
            return ".jpg";
        }
        if (isWebp(bytes)) {
            return ".webp";
        }
        throw new InvalidImageException("admin.catalog.package.image.invalidType");
    }

    private static boolean isPng(byte[] bytes) {
        return bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A;
    }

    private static boolean isJpeg(byte[] bytes) {
        return bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF;
    }

    private static boolean isWebp(byte[] bytes) {
        return bytes.length >= 12
                && bytes[0] == 'R'
                && bytes[1] == 'I'
                && bytes[2] == 'F'
                && bytes[3] == 'F'
                && bytes[8] == 'W'
                && bytes[9] == 'E'
                && bytes[10] == 'B'
                && bytes[11] == 'P';
    }

    public static class InvalidImageException extends RuntimeException {
        private final String messageKey;

        public InvalidImageException(String messageKey) {
            super(messageKey);
            this.messageKey = messageKey;
        }

        public String getMessageKey() {
            return messageKey;
        }
    }
}
