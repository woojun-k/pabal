package com.polarishb.pabal.security;

import com.polarishb.pabal.authorization.RbacPermissionStore;
import com.polarishb.pabal.support.PabalSpringBootIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@PabalSpringBootIntegrationTest
class RbacPermissionCacheIntegrationTest {

    @Autowired
    private RbacPermissionStore permissionStore;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    void permission_cache_left_without_expiry_by_partial_write_is_replaced_with_expiring_value() {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String cacheKey = "rbac:permissions:%s:%s".formatted(tenantId, userId);
        redisTemplate.opsForSet().add(cacheKey, "messenger:channel:delete:execute:any");

        assertThat(permissionStore.findPermissionValues(tenantId, userId)).isEmpty();

        assertThat(redisTemplate.getExpire(cacheKey)).isPositive();
        assertThat(permissionStore.findPermissionValues(tenantId, userId)).isEmpty();
    }
}
