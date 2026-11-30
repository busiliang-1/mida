package cn.iocoder.yudao.module.mate.framework.idempotent;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.PARAM_INVALID;

/**
 * /api/v1 幂等实现。用 Redis 锁串行化同一 Key，成功结果缓存后重放；失败不缓存。
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class ApiIdempotentAspect {

    private static final String HEADER = "Idempotency-Key";
    private static final String KEY_PREFIX = "mate:idempotent:";
    private static final int MAX_KEY_LENGTH = 128;

    private final StringRedisTemplate redisTemplate;
    private final RedissonClient redissonClient;
    private final ObjectMapper objectMapper;

    public ApiIdempotentAspect(StringRedisTemplate redisTemplate, RedissonClient redissonClient,
                               ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.redissonClient = redissonClient;
        this.objectMapper = objectMapper;
    }

    @Around("@annotation(apiIdempotent)")
    public Object around(ProceedingJoinPoint joinPoint, ApiIdempotent apiIdempotent) throws Throwable {
        String idempotencyKey = currentRequest().getHeader(HEADER);
        if (StrUtil.isBlank(idempotencyKey) || idempotencyKey.length() > MAX_KEY_LENGTH) {
            throw exception(PARAM_INVALID);
        }
        String requestHash = requestHash(joinPoint);
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        String scope = userId == null ? "anonymous" : userId.toString();
        String redisKey = KEY_PREFIX + scope + ":" + DigestUtil.sha256Hex(idempotencyKey);
        int timeout = Math.max(1, apiIdempotent.timeout());

        // 锁与结果缓存必须用不同 key：Redisson 锁是 hash，结果缓存是 string，同 key 会 WRONGTYPE
        RLock lock = redissonClient.getLock(redisKey + ":lock");
        boolean locked;
        try {
            locked = lock.tryLock(5, 30, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("幂等锁等待被中断", ex);
        }
        if (!locked) {
            throw exception(PARAM_INVALID);
        }
        try {
            String cached = redisTemplate.opsForValue().get(redisKey);
            if (cached != null) {
                CacheEntry entry = objectMapper.readValue(cached, CacheEntry.class);
                if (!requestHash.equals(entry.requestHash())) {
                    throw exception(PARAM_INVALID);
                }
                return entry.resultJson() == null ? null
                        : objectMapper.readValue(entry.resultJson(), returnType(joinPoint));
            }

            Object result = joinPoint.proceed();
            String resultJson = result == null ? null : objectMapper.writeValueAsString(result);
            CacheEntry entry = new CacheEntry(requestHash, resultJson);
            redisTemplate.opsForValue().set(redisKey, objectMapper.writeValueAsString(entry),
                    timeout, TimeUnit.SECONDS);
            return result;
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("幂等结果序列化失败", ex);
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private HttpServletRequest currentRequest() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            throw exception(PARAM_INVALID);
        }
        return attributes.getRequest();
    }

    private String requestHash(ProceedingJoinPoint joinPoint) {
        try {
            String method = joinPoint.getSignature().toLongString();
            return DigestUtil.sha256Hex(method + objectMapper.writeValueAsString(joinPoint.getArgs()));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("幂等参数序列化失败", ex);
        }
    }

    private Class<?> returnType(ProceedingJoinPoint joinPoint) {
        return ((MethodSignature) joinPoint.getSignature()).getReturnType();
    }

    private record CacheEntry(String requestHash, String resultJson) {
    }
}
