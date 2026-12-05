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
 * B-7 本地图片存储单测：白名单、大小上限、magic number、目录穿越防护、读回一致。
 */
class FileStorageServiceImplTest {

    @TempDir
    Path tempDir;

    /** 真实 PNG 文件头（89 50 4E 47 0D 0A 1A 0A）+ 一点负载 */
    private static byte[] png() {
        return new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4};
    }

    private static byte[] jpeg() {
        return new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private FileStorageServiceImpl service() {
        return new FileStorageServiceImpl(tempDir.toString());
    }

    @Test
    void storesAllowedImageAndReadsBack() {
        FileStorageServiceImpl service = service();

        FileStorageService.StoredFile stored = service.store(png(), "avatar.PNG");

        assertTrue(stored.url().startsWith("/api/v1/files/static/"), "URL 前缀应固定");
        assertTrue(stored.url().endsWith(".png"), "扩展名应统一小写");
        assertEquals("avatar.PNG", stored.name());
        assertEquals(png().length, stored.size());

        String filename = stored.url().substring("/api/v1/files/static/".length());
        FileStorageService.FileContent content = service.read(filename);
        assertNotNull(content);
        assertEquals("image/png", content.contentType());
        assertArrayEquals(png(), content.content());
    }

    @Test
    void acceptsJpegMagic() {
        FileStorageService.StoredFile stored = service().store(jpeg(), "photo.jpg");

        assertTrue(stored.url().endsWith(".jpg"));
    }

    @Test
    void rejectsDisallowedExtension() {
        FileStorageServiceImpl service = service();

        ServiceException ex = assertThrows(ServiceException.class, () -> service.store(png(), "evil.exe"));
        assertEquals(1006003, ex.getCode());

        assertThrows(ServiceException.class, () -> service.store(png(), "noext"));
        assertThrows(ServiceException.class, () -> service.store(png(), "shell.jsp"));
    }

    @Test
    void rejectsFakeContentWithImageExtension() {
        FileStorageServiceImpl service = service();

        // 扩展名是 png，内容不是图片：公开可读的文件不能被这样混进来
        ServiceException ex = assertThrows(ServiceException.class, () -> service.store(bytes("fake-png-content"), "a.png"));
        assertEquals(1006003, ex.getCode());

        assertEquals(1006003, assertThrows(ServiceException.class,
                () -> service.store(bytes("<html>"), "a.jpg")).getCode());
    }

    @Test
    void rejectsEmptyAndOversized() {
        FileStorageServiceImpl service = service();

        assertEquals(1006003, assertThrows(ServiceException.class, () -> service.store(new byte[0], "a.png")).getCode());

        byte[] tooBig = new byte[5 * 1024 * 1024 + 1];
        System.arraycopy(png(), 0, tooBig, 0, png().length); // 文件头合法，只超大小
        assertEquals(1006003, assertThrows(ServiceException.class, () -> service.store(tooBig, "a.png")).getCode());
    }

    @Test
    void originalNameCannotEscapeRoot() {
        FileStorageServiceImpl service = service();

        FileStorageService.StoredFile stored = service.store(png(), "../../evil.png");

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
