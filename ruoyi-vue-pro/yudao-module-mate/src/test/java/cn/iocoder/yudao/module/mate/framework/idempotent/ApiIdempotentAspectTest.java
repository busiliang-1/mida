package cn.iocoder.yudao.module.mate.framework.idempotent;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.PARAM_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ApiIdempotentAspectTest {

    private final Map<String, String> redis = new HashMap<>();
    private StringRedisTemplate redisTemplate;
    private RedissonClient redissonClient;
    private ApiIdempotentAspect aspect;
    private IdempotentOperation target;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenAnswer(inv -> redis.get(inv.getArgument(0)));
        doAnswer(inv -> {
            redis.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(valueOperations).set(anyString(), anyString(), anyLong(), any(TimeUnit.class));

        redissonClient = mock(RedissonClient.class);
        RLock lock = mock(RLock.class);
        when(redissonClient.getLock(anyString())).thenReturn(lock);
        when(lock.tryLock(anyLong(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);

        aspect = new ApiIdempotentAspect(redisTemplate, redissonClient, new ObjectMapper());
        AspectJProxyFactory factory = new AspectJProxyFactory(new IdempotentOperation());
        factory.addAspect(aspect);
        target = factory.getProxy();
    }

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void sameKeyAndArgumentsReplayFirstResult() {
        setRequest("key-123");

        assertEquals(42L, target.execute("same"));
        assertEquals(42L, target.execute("same"));
        assertEquals(1, target.getCalls());
    }

    @Test
    void sameKeyWithDifferentArgumentsIsRejected() {
        setRequest("key-123");
        target.execute("first");

        ServiceException ex = assertThrows(ServiceException.class, () -> target.execute("second"));

        assertEquals(PARAM_INVALID.getCode(), ex.getCode());
        assertEquals(1, target.getCalls());
    }

    @Test
    void differentKeysAllowSameArguments() {
        setRequest("key-123");
        target.execute("same");
        setRequest("key-456");

        assertEquals(42L, target.execute("same"));
        assertEquals(2, target.getCalls());
    }

    @Test
    void missingKeyIsRejected() {
        setRequest(null);

        ServiceException ex = assertThrows(ServiceException.class, () -> target.execute("same"));

        assertEquals(PARAM_INVALID.getCode(), ex.getCode());
        assertEquals(0, target.getCalls());
    }

    private void setRequest(String key) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (key != null) {
            request.addHeader("Idempotency-Key", key);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    static class IdempotentOperation {
        int calls;

        @ApiIdempotent(timeout = 600)
        public Long execute(String value) {
            calls++;
            return 42L;
        }

        int getCalls() {
            return calls;
        }
    }
}
