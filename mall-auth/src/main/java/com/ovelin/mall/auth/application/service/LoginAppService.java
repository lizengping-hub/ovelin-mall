package com.ovelin.mall.auth.application.service;

import com.ovelin.mall.auth.application.assembler.IdentifierAssembler;
import com.ovelin.mall.auth.application.command.LoginCommand;
import com.ovelin.mall.auth.application.port.OvelinPasswordEncoder;
import com.ovelin.mall.auth.application.port.PasswordPolicy;
import com.ovelin.mall.auth.application.port.VerificationCodeVerifier;
import com.ovelin.mall.auth.domain.exception.*;
import com.ovelin.mall.auth.domain.exception.face.AuthDomainException;
import com.ovelin.mall.auth.domain.model.aggregate.UserPassword;
import com.ovelin.mall.auth.domain.model.enums.IdentityType;
import com.ovelin.mall.auth.domain.model.identityIdentifier.IdentityIdentifier;
import com.ovelin.mall.auth.domain.model.valueobject.Password;
import com.ovelin.mall.auth.domain.repository.LoginAccountRepository;
import com.ovelin.mall.auth.domain.repository.UserPasswordRepository;
import com.ovelin.mall.auth.domain.service.LoginFailedAttemptsService;
import com.ovelin.mall.common.exception.global.InvalidArgumentException;
import com.ovelin.mall.common.sharding.core.ov.ShardedId;
import com.ovelin.mall.user.api.UserApi;
import com.ovelin.mall.user.api.UserDTO;
import com.ovelin.mall.user.api.UserQueryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;


@Slf4j
@Service
@RequiredArgsConstructor
public class LoginAppService {
    private final LoginAccountRepository loginAccountRepository;
    private final UserPasswordRepository userPasswordRepository;
    private final OvelinPasswordEncoder passwordEncoder;
    private final VerificationCodeVerifier codeVerifier;
    private final PasswordPolicy passwordPolicy;
    private final LoginFailedAttemptsService loginFailedAttemptsService;
    private final UserApi userApi;
    private final UserQueryService userQueryService;

    public void login(LoginCommand command){
        commandValidation(command);
        ShardedId userId = loginVerify(command);
        UserDTO userDTO = userQueryService.findById(userId.value());
        if (userDTO.getStatus())

    }
    private ShardedId loginVerify(LoginCommand command){
        IdentityType identityType = IdentityType.fromCode(command.type());
        IdentityIdentifier identifier = IdentifierAssembler.toIdentityIdentifier(identityType, command.identifier());
        requireLoginFailedAttempts(identifier);
        try {
            verifyCodeIfNeeded(identifier, command.verifyCode(), codeVerifier);
            ShardedId userId = requireUserId(identifier, command);
            verifyPasswordIfNeeded(command, userId);
            try {
                loginFailedAttemptsService.reset(identifier);
            } catch (Exception ex) {
                log.error(ex.getMessage());
            }
            return userId;
        } catch (AuthDomainException e) {
            try {
                loginFailedAttemptsService.increment(identifier, passwordPolicy.lockDuration());
            } catch (Exception ex) {
                log.error(ex.getMessage());
            }

            throw e;
        }

    }
    private void verifyPasswordIfNeeded(LoginCommand command, ShardedId userId) {
        if (command.password() != null){
            Password password = Password.reconstitute(command.password());
            Optional<UserPassword> optionalUserPassword = userPasswordRepository.findByUserId(userId);
            if (optionalUserPassword.isEmpty()){
                throw new UsernameOrPasswordFailedException();
            }
            UserPassword userPassword = optionalUserPassword.get();
            if (userPassword.getFailedAttempts() > passwordPolicy.maxFailedAttempts()){
                throw new UsernameOrPasswordFailedException();
            }
            if (userPassword.isLocked(Instant.now())){
                throw new AccountLockedException(userId, userPassword.getLockedUntil());
            }
            if (!passwordEncoder.matches(password, userPassword.getEncodedPassword())){

                throw new UsernameOrPasswordFailedException();
            }
        }
    }

    private static void commandValidation(LoginCommand command){
        if (command.password() == null && command.verifyCode() == null){
            throw new InvalidArgumentException("密码和验证码至少提供一个");
        }
        if (command.password() != null && command.verifyCode() != null){
            throw new InvalidArgumentException("密码和验证码只需提供一个");
        }
    }
    public static void verifyCodeIfNeeded(IdentityIdentifier identifier, String code, VerificationCodeVerifier verificationCodeVerifier) {
        if (!identifier.type().needVerifyCode()) {
            return;
        }
        if (code != null && !verificationCodeVerifier.verify(identifier, code)) {
            throw new VerificationFailedException();
        }
    }
    public ShardedId requireUserId(IdentityIdentifier identifier, LoginCommand command){
        Optional<ShardedId> optionalUserId = loginAccountRepository.findUserIdByIdentity(identifier);
        if (optionalUserId.isPresent()){
            return optionalUserId.get();
        }
        if (command.password() != null){
            throw new UsernameOrPasswordFailedException();
        }
        if (command.verifyCode() != null){
            throw new IdentifierNotExistException(identifier);
        }
        throw new AuthFailedException();
    }
    private void requireLoginFailedAttempts(IdentityIdentifier identifier){
        if (loginFailedAttemptsService.get(identifier) >= passwordPolicy.maxFailedAttempts()){
            throw new ReachLoginFailedAttemptsLimitException();
        }
    }


}
