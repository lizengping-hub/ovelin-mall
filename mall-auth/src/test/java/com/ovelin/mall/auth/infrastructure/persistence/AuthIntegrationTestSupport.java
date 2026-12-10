package com.ovelin.mall.auth.infrastructure.persistence;

import com.ovelin.mall.common.sharding.core.ov.ShardId;
import com.ovelin.mall.common.sharding.core.ov.ShardedId;
import com.ovelin.mall.id.generator.api.IdGenerationCommand;
import com.ovelin.mall.id.generator.api.IdGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@SpringBootTest
public abstract class AuthIntegrationTestSupport {
    private static final ShardId SHARD = ShardId.of(1);
    private static final List<String> TABLES = List.of("login_account","user_identity", "identity_lookup", "user_password", "user_mfa_factor", "user");
    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected StringRedisTemplate redisTemplate;

    @Autowired
    protected IdGenerator idGenerator;

    @BeforeEach
    void cleanTables() {
        for (String table : TABLES) {
            jdbcTemplate.update("delete from " + table);
        }
    }
    @BeforeEach
    void cleanRedis() {
        redisTemplate.execute((RedisCallback<Void>) conn -> {
            conn.serverCommands().flushDb();
            return null;
        });
    }
    /** 生成落在指定分片的 id，保证走分片路由时能解码出分片 */
    protected ShardedId newId(String businessType) {
        return idGenerator.nextId(IdGenerationCommand.builder(businessType).shardId(SHARD).build());
    }
    /** 生成落在指定分片的 id，保证走分片路由时能解码出分片 */
    protected ShardedId newId(String businessType, int shard) {
        return idGenerator.nextId(IdGenerationCommand.builder(businessType).shardId(shard).build());
    }

    /** TIMESTAMP(3) 只有毫秒精度，断言前统一截断 */
    protected static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }
}