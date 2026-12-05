package cn.iocoder.yudao.module.mate.service.file;

import cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 本地磁盘存储实现。
 *
 * <p>安全要点：落盘文件名只由 UUID + 白名单扩展名组成，原始文件名<b>不参与路径</b>，
 * 因此不存在目录穿越；内容侧再按 magic number 确认真实类型（扩展名可以改，内容不能）；
 * 读取时再做一次「文件名白名单 + 归一化后仍在根目录内」双校验。</p>
 */
@Service
public class FileStorageServiceImpl implements FileStorageService {

    /** 5MB 上限：动态图/头像够用，也避免一次请求把内存打满 */
    private static final long MAX_SIZE = 5L * 1024 * 1024;

    private static final Set<String> ALLOWED_EXT = Set.of("jpg", "jpeg", "png", "gif", "webp");

    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "jpg", "image/jpeg", "jpeg", "image/jpeg", "png", "image/png",
            "gif", "image/gif", "webp", "image/webp");

    /** 落盘文件名只可能是 32 位十六进制 + 白名单扩展名 */
    private static final Pattern SAFE_FILENAME = Pattern.compile("^[0-9a-f]{32}\\.(jpg|jpeg|png|gif|webp)$");

    private static final String URL_PREFIX = "/api/v1/files/static/";

    private final Path root;

    public FileStorageServiceImpl(@Value("${mate.file.upload-dir:uploads}") String uploadDir) {
        this.root = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    @Override
    public StoredFile store(byte[] content, String originalName) {
        if (content == null || content.length == 0) {
            throw exception(ErrorCodeConstants.FILE_INVALID);
        }
        if (content.length > MAX_SIZE) {
            throw exception(ErrorCodeConstants.FILE_INVALID);
        }
        String ext = extensionOf(originalName);
        if (!ALLOWED_EXT.contains(ext)) {
            throw exception(ErrorCodeConstants.FILE_INVALID);
        }
        // 扩展名可以随便改，内容不能：文件是公开可读的，必须确认它真的是图片
        if (!matchesMagic(ext, content)) {
            throw exception(ErrorCodeConstants.FILE_INVALID);
        }
        String filename = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        try {
            Files.createDirectories(root);
            Files.write(root.resolve(filename), content);
        } catch (IOException e) {
            // 磁盘写失败是服务端故障，不能伪装成参数错误，交给全局处理器按 500 报
            throw new UncheckedIOException("保存上传文件失败", e);
        }
        return new StoredFile(URL_PREFIX + filename, displayName(originalName), content.length);
    }

    @Override
    public FileContent read(String filename) {
        if (filename == null || !SAFE_FILENAME.matcher(filename).matches()) {
            return null;
        }
        Path target = root.resolve(filename).normalize();
        if (!target.startsWith(root) || !Files.isRegularFile(target)) {
            return null;
        }
        try {
            return new FileContent(Files.readAllBytes(target),
                    CONTENT_TYPES.getOrDefault(extensionOf(filename), "application/octet-stream"));
        } catch (IOException e) {
            throw new UncheckedIOException("读取上传文件失败", e);
        }
    }

    /**
     * 按文件头（magic number）确认真实类型，防止把任意内容改个后缀就传上来。
     * 只认白名单里的四种，避免误伤：前端上传的都是真图片。
     */
    private boolean matchesMagic(String ext, byte[] content) {
        return switch (ext) {
            case "jpg", "jpeg" -> content.length >= 3
                    && (content[0] & 0xFF) == 0xFF && (content[1] & 0xFF) == 0xD8 && (content[2] & 0xFF) == 0xFF;
            case "png" -> content.length >= 8
                    && (content[0] & 0xFF) == 0x89 && content[1] == 0x50 && content[2] == 0x4E && content[3] == 0x47;
            case "gif" -> content.length >= 6
                    && content[0] == 'G' && content[1] == 'I' && content[2] == 'F' && content[3] == '8'
                    && (content[4] == '7' || content[4] == '9') && content[5] == 'a';
            case "webp" -> content.length >= 12
                    && content[0] == 'R' && content[1] == 'I' && content[2] == 'F' && content[3] == 'F'
                    && content[8] == 'W' && content[9] == 'E' && content[10] == 'B' && content[11] == 'P';
            default -> false;
        };
    }

    /** 只取扩展名：原始文件名里的路径、参数一律丢弃 */
    private String extensionOf(String name) {        if (name == null) {
            return "";
        }
        String base = displayName(name);
        int dot = base.lastIndexOf('.');
        if (dot < 0 || dot == base.length() - 1) {
            return "";
        }
        return base.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** 回显用的文件名：去掉任何目录部分，避免把用户机器上的路径暴露出去 */
    private String displayName(String name) {
        if (name == null || name.isBlank()) {
            return "unnamed";
        }
        String base = name.replace('\\', '/');
        int slash = base.lastIndexOf('/');
        return slash >= 0 ? base.substring(slash + 1) : base;
    }
}
