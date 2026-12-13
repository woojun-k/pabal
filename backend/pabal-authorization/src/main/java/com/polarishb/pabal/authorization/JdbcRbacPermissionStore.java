package com.polarishb.pabal.authorization;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Component
public class JdbcRbacPermissionStore implements RbacPermissionStore {

    private static final Duration CACHE_TTL = Duration.ofMinutes(5);
    private static final String VALUE_DELIMITER = "\n";

    private static final String FIND_PERMISSION_VALUES = """
            SELECT DISTINCT p.value
            FROM rbac_user_role ur
            JOIN rbac_role r
              ON r.tenant_id = ur.tenant_id
             AND r.id = ur.role_id
            JOIN rbac_role_permission rp
              ON rp.tenant_id = r.tenant_id
             AND rp.role_id = r.id
            JOIN rbac_permission p
              ON p.id = rp.permission_id
            WHERE ur.tenant_id = :tenantId
              AND ur.user_id = :userId
              AND ur.revoked_at IS NULL
              AND r.status = 'ACTIVE'
            """;

    private final JdbcClient jdbcClient;
    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    @Autowired
    public JdbcRbacPermissionStore(
            ObjectProvider<DataSource> dataSourceProvider,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider
    ) {
        this(createJdbcClient(dataSourceProvider), redisTemplateProvider);
    }

    JdbcRbacPermissionStore(
            JdbcClient jdbcClient,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider
    ) {
        this.jdbcClient = jdbcClient;
        this.redisTemplateProvider = Objects.requireNonNull(redisTemplateProvider, "redisTemplateProvider must not be null");
    }

    private static JdbcClient createJdbcClient(ObjectProvider<DataSource> dataSourceProvider) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        return dataSource == null ? null : JdbcClient.create(dataSource);
    }

    @Override
    public Set<String> findPermissionValues(UUID tenantId, UUID userId) {
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");

        Set<String> cachedPermissions = findCachedPermissionValues(tenantId, userId);
        if (cachedPermissions != null) {
            return cachedPermissions;
        }

        if (jdbcClient == null) {
            return Set.of();
        }

        List<String> permissions = jdbcClient.sql(FIND_PERMISSION_VALUES)
                .param("tenantId", tenantId)
                .param("userId", userId)
                .query(String.class)
                .list();

        Set<String> permissionSet = Set.copyOf(permissions);
        cachePermissionValues(tenantId, userId, permissionSet);
        return permissionSet;
    }

    @Override
    public void evictPermissionValues(UUID tenantId, UUID userId) {
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");

        StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate == null) {
            return;
        }

        try {
            redisTemplate.delete(cacheKey(tenantId, userId));
        } catch (RuntimeException ignored) {
            // Permission eviction is best effort; the DB remains the source of truth.
        }
    }

    private Set<String> findCachedPermissionValues(UUID tenantId, UUID userId) {
        StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate == null) {
            return null;
        }

        String cacheKey = cacheKey(tenantId, userId);
        try {
            String cachedValue = redisTemplate.opsForValue().get(cacheKey);
            if (cachedValue == null) {
                return null;
            }
            return cachedValue.isEmpty() ? Set.of() : Set.of(cachedValue.split(VALUE_DELIMITER));
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private void cachePermissionValues(UUID tenantId, UUID userId, Set<String> permissionValues) {
        StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate == null) {
            return;
        }

        try {
            // 값과 TTL을 한 명령으로 기록한다. 나누면 중간에 실패했을 때 만료되지 않는 권한 캐시가 남는다.
            redisTemplate.opsForValue().set(
                    cacheKey(tenantId, userId),
                    String.join(VALUE_DELIMITER, permissionValues),
                    CACHE_TTL
            );
        } catch (RuntimeException ignored) {
            // Cache failures must not change authorization truth; fall back to DB on the next request.
        }
    }

    private String cacheKey(UUID tenantId, UUID userId) {
        return "rbac:permissions:%s:%s".formatted(tenantId, userId);
    }
}
