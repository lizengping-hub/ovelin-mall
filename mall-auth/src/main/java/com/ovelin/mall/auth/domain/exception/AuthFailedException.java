package com.ovelin.mall.auth.domain.exception;

import com.ovelin.mall.auth.domain.exception.face.AuthDomainException;
import com.ovelin.mall.auth.domain.exception.face.AuthErrorCode;

public class AuthFailedException extends AuthDomainException {
    public AuthFailedException() {
        super(AuthErrorCode.AUTHENTICATION_FAILED, "认证失败");
    }
}
