package com.ovelin.mall.auth.domain.exception;

import com.ovelin.mall.auth.domain.exception.face.AuthDomainException;
import com.ovelin.mall.auth.domain.exception.face.AuthErrorCode;

public class ReachLoginFailedAttemptsLimitException extends AuthDomainException {
    public ReachLoginFailedAttemptsLimitException() {
        super(AuthErrorCode.REACH_LOGIN_FAILED_ATTEMPTS_LIMIT, "已达到最大错误次数，请稍后重试");
    }
}
