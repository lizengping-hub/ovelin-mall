package com.ovelin.mall.auth.infrastructure.persistence.redis;

import com.ovelin.mall.auth.domain.model.identityIdentifier.IdentityIdentifier;
import com.ovelin.mall.auth.domain.model.identityIdentifier.PhoneIdentifier;
import com.ovelin.mall.auth.infrastructure.persistence.AuthIntegrationTestSupport;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

public class RedisLoginFailedAttemptsServiceIT extends AuthIntegrationTestSupport {
    @Autowired
    private RedisLoginFailedAttemptsService redisLoginFailedAttemptsService;
    private static final IdentityIdentifier PHONE =
            PhoneIdentifier.from("13800000001");

    @Test
    void getZero(){
        int attempts = this.redisLoginFailedAttemptsService.get(PHONE);
        assertThat(attempts).isZero();
    }
    @Test
    void increment() throws InterruptedException {
        this.redisLoginFailedAttemptsService.increment(PHONE, Duration.ofSeconds(1));
        int attempts = this.redisLoginFailedAttemptsService.get(PHONE);
        assertThat(attempts).isEqualTo(1);
        this.redisLoginFailedAttemptsService.increment(PHONE, Duration.ofSeconds(1));
        int attempts2 = this.redisLoginFailedAttemptsService.get(PHONE);
        assertThat(attempts2).isEqualTo(2);
        Thread.sleep(1500);
        int attemptsAfter = this.redisLoginFailedAttemptsService.get(PHONE);
        assertThat(attemptsAfter).isEqualTo(0);
    }
    @Test
    void reset() {
        this.redisLoginFailedAttemptsService.increment(PHONE, Duration.ofSeconds(10));
        int attempts = this.redisLoginFailedAttemptsService.get(PHONE);
        assertThat(attempts).isEqualTo(1);
        this.redisLoginFailedAttemptsService.reset(PHONE);
        int attemptsAfterReset = this.redisLoginFailedAttemptsService.get(PHONE);
        assertThat(attemptsAfterReset).isEqualTo(0);
    }
}
