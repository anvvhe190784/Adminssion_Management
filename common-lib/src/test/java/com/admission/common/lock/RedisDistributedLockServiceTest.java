package com.admission.common.lock;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedisDistributedLockServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void tryLock_shouldReturnTokenWhenAcquiredAndEmptyWhenContended() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.setIfAbsent(eq("lock:1"), anyString(), eq(Duration.ofSeconds(5)))).thenReturn(true);

        RedisDistributedLockService lockService = new RedisDistributedLockService(redis);
        Optional<String> token = lockService.tryLock("lock:1", Duration.ofSeconds(5));
        assertThat(token).isPresent();

        when(ops.setIfAbsent(eq("lock:1"), anyString(), eq(Duration.ofSeconds(5)))).thenReturn(false);
        assertThat(lockService.tryLock("lock:1", Duration.ofSeconds(5))).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void unlock_shouldExecuteLuaReleaseScriptWithOwnershipToken() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), eq(List.of("lock:1")), eq("tok-123"))).thenReturn(1L);

        RedisDistributedLockService lockService = new RedisDistributedLockService(redis);
        assertThat(lockService.unlock("lock:1", "tok-123")).isTrue();
        verify(redis).execute(any(RedisScript.class), eq(List.of("lock:1")), eq("tok-123"));
    }
}
