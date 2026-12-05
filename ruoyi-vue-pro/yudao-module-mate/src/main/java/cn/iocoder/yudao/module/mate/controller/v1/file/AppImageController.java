package cn.iocoder.yudao.module.mate.controller.v1.file;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mate.framework.auth.RequireAuthLevel;
import cn.iocoder.yudao.module.mate.service.file.FileStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * M8 用户端图片上传（B-7）。
 *
 * <p>读接口放在 {@code /api/v1/files/static/**} 而不是 {@code /uploads/**}：
 * H5 开发服务器的代理只转发 {@code /api}、{@code /app-api}、{@code /admin-api}、{@code /ws}，
 * 放在 {@code /api} 下才能直接被前端引用，不需要额外配代理或改 vite 配置。</p>
 *
 * <p>类名不叫 {@code AppFileController}：底座 {@code yudao-module-infra} 已有同名类，
 * Spring 默认按简单类名生成 bean 名，同名会抛 ConflictingBeanDefinitionException 起不来。</p>
 */
@Tag(name = "用户端 - 文件")
@RestController
@RequestMapping("/api/v1/files")
@Validated
public class AppImageController {

    private static final String IDEMPOTENT_KEY_PREFIX = "mate:file:upload:";
    /** 缓存值用不可见字符分隔，避免文件名里出现分隔符把结果截断 */
    private static final String FIELD_SEP = "\u0001";
    private static final long IDEMPOTENT_TTL_MINUTES = 10;

    @Resource
    private FileStorageService fileStorageService;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Schema(name = "FileUploadRespVO")
    public record UploadRespVO(String url, String name, Long size) {
    }

    @PostMapping("/upload")
    @Operation(summary = "上传图片（需 L2；jpg/png/gif/webp，单张 ≤5MB）")
    @RequireAuthLevel(2)
    public CommonResult<UploadRespVO> upload(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                             @RequestParam("file") MultipartFile file) throws IOException {
        // 幂等：同一 key 重复提交直接返回首次结果，不再落一份重复文件
        String cacheKey = IDEMPOTENT_KEY_PREFIX + idempotencyKey;
        String cached = stringRedisTemplate.opsForValue().get(cacheKey);
        if (cached != null) {
            return success(parse(cached));
        }
        FileStorageService.StoredFile stored = fileStorageService.store(file.getBytes(), file.getOriginalFilename());
        UploadRespVO respVO = new UploadRespVO(stored.url(), stored.name(), stored.size());
        stringRedisTemplate.opsForValue().set(cacheKey, serialize(respVO), IDEMPOTENT_TTL_MINUTES, TimeUnit.MINUTES);
        return success(respVO);
    }

    @GetMapping("/static/{filename}")
    @PermitAll
    @Operation(summary = "读取已上传的图片（公开，供 <img> 直接引用）")
    public void download(@PathVariable("filename") String filename, HttpServletResponse response) throws IOException {
        FileStorageService.FileContent content = fileStorageService.read(filename);
        if (content == null) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        response.setContentType(content.contentType());
        response.setContentLength(content.content().length);
        response.getOutputStream().write(content.content());
    }

    private String serialize(UploadRespVO respVO) {
        return respVO.url() + FIELD_SEP + respVO.name() + FIELD_SEP + respVO.size();
    }

    private UploadRespVO parse(String cached) {
        String[] parts = cached.split(FIELD_SEP, 3);
        return new UploadRespVO(parts[0], parts.length > 1 ? parts[1] : "", parts.length > 2 ? Long.valueOf(parts[2]) : 0L);
    }
}
