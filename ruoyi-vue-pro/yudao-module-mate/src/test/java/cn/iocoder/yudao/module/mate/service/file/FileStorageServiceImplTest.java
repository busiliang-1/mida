package cn.iocoder.yudao.module.mate.service.file;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * B-7 本地图片存储单测：白名单、大小上限、目录穿越防护、读回一致。
 */
class FileStorageServiceImplTest {

    @TempDir
    Path tempDir;

    private FileStorageServiceImpl service() {
        return new FileStorageServiceImpl(tempDir.toString());
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void storesAllowedImageAndReadsBack() {
        FileStorageServiceImpl service = service();

        FileStorageService.StoredFile stored = service.store(bytes("fake-png"), "avatar.PNG");

        assertTrue(stored.url().startsWith("/api/v1/files/static/"), "URL 前缀应固定");
        assertTrue(stored.url().endsWith(".png"), "扩展名应统一小写");
        assertEquals("avatar.PNG", stored.name());
        assertEquals(8, stored.size());

        String filename = stored.url().substring("/api/v1/files/static/".length());
        FileStorageService.FileContent content = service.read(filename);
        assertNotNull(content);
        assertEquals("image/png", content.contentType());
        assertArrayEquals(bytes("fake-png"), content.content());
    }

    @Test
    void rejectsDisallowedExtension() {
        FileStorageServiceImpl service = service();

        ServiceException ex = assertThrows(ServiceException.class, () -> service.store(bytes("x"), "evil.exe"));
        assertEquals(1006003, ex.getCode());

        assertThrows(ServiceException.class, () -> service.store(bytes("x"), "noext"));
        assertThrows(ServiceException.class, () -> service.store(bytes("x"), "shell.jsp"));
    }

    @Test
    void rejectsEmptyAndOversized() {
        FileStorageServiceImpl service = service();

        assertEquals(1006003, assertThrows(ServiceException.class, () -> service.store(new byte[0], "a.png")).getCode());
        byte[] tooBig = new byte[5 * 1024 * 1024 + 1];
        assertEquals(1006003, assertThrows(ServiceException.class, () -> service.store(tooBig, "a.png")).getCode());
    }

    @Test
    void originalNameCannotEscapeRoot() {
        FileStorageServiceImpl service = service();

        FileStorageService.StoredFile stored = service.store(bytes("x"), "../../evil.png");

        // 落盘路径只由 UUID 决定，原始名里的 ../ 不生效；回显名也去掉目录部分
        assertEquals("evil.png", stored.name());
        String filename = stored.url().substring("/api/v1/files/static/".length());
        assertTrue(Files.isRegularFile(tempDir.resolve(filename)));
        assertNull(service.read("../" + filename), "读取侧也要挡住穿越");
    }

    @Test
    void readRejectsUnknownOrUnsafeFilename() {
        FileStorageServiceImpl service = service();

        assertNull(service.read("not-a-uuid.png"));
        assertNull(service.read("../../etc/passwd"));
        assertNull(service.read("0123456789abcdef0123456789abcdef.png"), "文件不存在应返回 null");
    }
}
