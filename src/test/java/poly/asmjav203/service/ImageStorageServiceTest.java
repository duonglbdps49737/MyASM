package poly.asmjav203.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import poly.asmjav203.service.ImageStorageService.InvalidImageException;

class ImageStorageServiceTest {
    private static final byte[] PNG_HEADER = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
    private static final byte[] JPEG_HEADER = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
    private static final byte[] WEBP_HEADER =
            new byte[] {'R', 'I', 'F', 'F', 0x24, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P'};

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("TC-ADM-012 — Lưu ảnh PNG hợp lệ với tên an toàn vào /images/uploads/")
    void storePackageImage_validPng_savesFileAndReturnsPublicUrl() throws Exception {
        ImageStorageService service = new ImageStorageService(tempDir);
        MockMultipartFile file = new MockMultipartFile("imageFile", "../../evil.png", "image/png", PNG_HEADER);

        String url = service.storePackageImage(file);

        assertTrue(url.startsWith("/images/uploads/") && url.endsWith(".png"));
        String storedName = url.substring("/images/uploads/".length());
        assertTrue(Files.exists(tempDir.resolve(storedName)));
    }

    @Test
    @DisplayName("TC-ADM-012 — Lưu ảnh JPEG và WEBP hợp lệ đúng phần mở rộng tệp")
    void storePackageImage_validJpegAndWebp_savesFiles() throws Exception {
        ImageStorageService service = new ImageStorageService(tempDir);
        MockMultipartFile jpeg = new MockMultipartFile("imageFile", "photo.jpeg", "image/jpeg", JPEG_HEADER);
        MockMultipartFile webp = new MockMultipartFile("imageFile", "photo.webp", "image/webp", WEBP_HEADER);

        assertTrue(service.storePackageImage(jpeg).endsWith(".jpg"));
        assertTrue(service.storePackageImage(webp).endsWith(".webp"));
    }

    @Test
    @DisplayName("TC-ADM-013 — Từ chối tệp SVG (nguy cơ mã độc) và tệp đổi đuôi giả mạo ảnh")
    void validatePackageImage_svgOrInvalidBytes_throwsInvalidType() {
        ImageStorageService service = new ImageStorageService(tempDir);
        MockMultipartFile svg = new MockMultipartFile(
                "imageFile", "evil.svg", "image/svg+xml", "<svg onload='alert(1)'></svg>".getBytes());
        MockMultipartFile fakePng = new MockMultipartFile(
                "imageFile", "fake.png", "image/png", "not-actually-a-png".getBytes());

        InvalidImageException svgEx = assertThrows(InvalidImageException.class, () -> service.validatePackageImage(svg));
        InvalidImageException fakeEx =
                assertThrows(InvalidImageException.class, () -> service.validatePackageImage(fakePng));

        assertEquals("admin.catalog.package.image.invalidType", svgEx.getMessageKey());
        assertEquals("admin.catalog.package.image.invalidType", fakeEx.getMessageKey());
    }

    @Test
    @DisplayName("TC-ADM-014 — Từ chối tệp ảnh có dung lượng vượt quá 2MB")
    void validatePackageImage_oversized_throwsTooLarge() {
        ImageStorageService service = new ImageStorageService(tempDir);
        byte[] big = new byte[(int) ImageStorageService.MAX_IMAGE_BYTES + 1];
        System.arraycopy(PNG_HEADER, 0, big, 0, PNG_HEADER.length);
        MockMultipartFile oversized = new MockMultipartFile("imageFile", "big.png", "image/png", big);

        InvalidImageException ex =
                assertThrows(InvalidImageException.class, () -> service.validatePackageImage(oversized));
        assertEquals("admin.catalog.package.image.tooLarge", ex.getMessageKey());
    }
}
