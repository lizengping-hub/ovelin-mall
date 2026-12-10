package com.ovelin.mall.auth.infrastructure.persistence.redis;

import com.ovelin.mall.auth.domain.model.identityIdentifier.IdentityIdentifier;
import com.ovelin.mall.auth.domain.service.LoginFailedAttemptsService;
import lombok.AllArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;

@Service
@AllArgsConstructor
public class RedisLoginFailedAttemptsService implements LoginFailedAttemptsService {
    private final StringRedisTemplate redis;

    private static final DefaultRedisScript<Long> INCREMENT_SCRIPT = new DefaultRedisScript<>("""
        local current = redis.call('INCR', KEYS[1])
        if current == 1 then
            redis.call('EXPIRE', KEYS[1], ARGV[1])
        end
        return current
        """, Long.class);

    @Override
    public void increment(IdentityIdentifier identifier, Duration duration) {
        redis.execute(INCREMENT_SCRIPT, List.of(key(identifier)), String.valueOf(duration.toSeconds()));
    }
    @Override
    public void reset(IdentityIdentifier identifier){
        redis.delete(key(identifier));
    }
    @Override
    public int get(IdentityIdentifier identifier){
        String valueStr = redis.opsForValue().get(key(identifier));
        if (valueStr == null){
            return 0;
        }
        return Integer.parseInt(valueStr);
    }
    private static String key(IdentityIdentifier identifier){
        return "auth:login:failed_attempts:" + identifier.type().getCode() + ":" + identifier.value();
    }
}
