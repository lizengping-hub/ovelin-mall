package com.ovelin.mall.auth.domain.service;

import com.ovelin.mall.auth.domain.model.identityIdentifier.IdentityIdentifier;

import java.time.Duration;

public interface LoginFailedAttemptsService {
    void increment(IdentityIdentifier identifier,  Duration duration);
    void reset(IdentityIdentifier identifier);
    int get(IdentityIdentifier identifier);
}
