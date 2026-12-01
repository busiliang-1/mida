package cn.iocoder.yudao.module.mate.service.match;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MatchServiceImplTest {

    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;
    @InjectMocks
    private MatchServiceImpl matchService;

    private String quotaKey(Long userId) {
        return "swipe:quota:" + userId + ":" + LocalDate.now();
    }

    @Test
    void remainQuotaReturnsFullWhenNoSwipes() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(quotaKey(7L))).thenReturn(null);

        assertEquals(50, matchService.remainQuota(7L));
    }

    @Test
    void remainQuotaSubtractsUsed() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(quotaKey(7L))).thenReturn("7");

        assertEquals(43, matchService.remainQuota(7L));
    }

    @Test
    void remainQuotaNeverNegative() {
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(quotaKey(7L))).thenReturn("60");

        assertEquals(0, matchService.remainQuota(7L));
    }

    @Mock
    private org.springframework.data.redis.core.HashOperations<String, Object, Object> hashOperations;

    @SuppressWarnings("unchecked")
    private void mockLocations(String viewerLng, String viewerLat, String targetLng, String targetLat) {
        when(stringRedisTemplate.opsForHash()).thenReturn((org.springframework.data.redis.core.HashOperations) hashOperations);
        java.util.Map<Object, Object> viewer = viewerLng == null ? java.util.Map.of()
                : java.util.Map.of("lng", viewerLng, "lat", viewerLat);
        java.util.Map<Object, Object> target = targetLng == null ? java.util.Map.of()
                : java.util.Map.of("lng", targetLng, "lat", targetLat);
        when(hashOperations.entries("mate:location:7")).thenReturn(viewer);
        when(hashOperations.entries("mate:location:8")).thenReturn(target);
    }

    @Test
    void fuzzyDistanceReturnsNullWhenLocationMissing() {
        mockLocations(null, null, "116.40", "39.90");

        assertEquals(null, matchService.fuzzyDistance(7L, 8L));
    }

    @Test
    void fuzzyDistanceBucketsUnder1Km() {
        mockLocations("116.40", "39.90", "116.401", "39.90");

        assertEquals("1km内", matchService.fuzzyDistance(7L, 8L));
    }

    @Test
    void fuzzyDistanceBucketsUnder3Km() {
        mockLocations("116.40", "39.90", "116.41", "39.91");

        assertEquals("3km内", matchService.fuzzyDistance(7L, 8L));
    }

    @Test
    void reportLocationAlsoStoresUserLocationHash() {
        when(stringRedisTemplate.opsForGeo()).thenReturn(geoOperations);
        when(stringRedisTemplate.opsForHash()).thenReturn((org.springframework.data.redis.core.HashOperations) hashOperations);

        matchService.reportLocation(7L, 116.40, 39.90, "110100");

        org.mockito.Mockito.verify(hashOperations).putAll(org.mockito.ArgumentMatchers.eq("mate:location:7"),
                org.mockito.ArgumentMatchers.argThat(m -> "116.4".equals(String.valueOf(m.get("lng")))
                        && "39.9".equals(String.valueOf(m.get("lat")))));
    }

    @Mock
    private org.springframework.data.redis.core.GeoOperations<String, String> geoOperations;
}
