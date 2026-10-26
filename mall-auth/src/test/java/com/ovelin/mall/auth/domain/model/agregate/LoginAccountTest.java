package com.ovelin.mall.auth.domain.model.agregate;

import com.ovelin.mall.auth.domain.exception.IdentifierAlreadyBoundException;
import com.ovelin.mall.auth.domain.exception.IdentityNotExistException;
import com.ovelin.mall.auth.domain.exception.MfaFactorNotExistException;
import com.ovelin.mall.auth.domain.model.aggregate.LoginAccount;
import com.ovelin.mall.auth.domain.model.aggregate.UserMfaFactor;
import com.ovelin.mall.auth.domain.model.aggregate.UserIdentity;
import com.ovelin.mall.auth.domain.model.enums.MfaFactorStatus;
import com.ovelin.mall.auth.domain.model.enums.MfaFactorType;
import com.ovelin.mall.auth.domain.model.identityIdentifier.IdentityIdentifier;
import com.ovelin.mall.auth.domain.model.identityIdentifier.PhoneIdentifier;
import com.ovelin.mall.auth.domain.model.identityIdentifier.UserNameIdentifier;
import com.ovelin.mall.common.exception.global.InvalidArgumentException;
import com.ovelin.mall.common.exception.global.InvalidStatusException;
import com.ovelin.mall.common.sharding.core.ov.ShardedId;

import org.junit.jupiter.api.ClassOrderer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestClassOrder;
import org.junit.jupiter.api.TestMethodOrder;

import java.time.Instant;

import static com.ovelin.mall.common.sharding.core.ov.ShardedId.of;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@TestClassOrder(ClassOrderer.OrderAnnotation.class)
class LoginAccountTest {

    private static final Instant NOW = Instant.parse("2026-10-14T00:00:00Z");
    private static final IdentityIdentifier PHONE_IDENTITY_IDENTIFIER = PhoneIdentifier.from("13800000000");
    private static final IdentityIdentifier USERNAME_IDENTITY_IDENTIFIER = UserNameIdentifier.from("alice");
    private static final ShardedId USER = of(1, 100);
    private static final ShardedId USERNAME_ID = of(1, 101);
    private static final ShardedId PHONE_ID = of(1, 102);
    private static final ShardedId EMAIL_ID = of(1, 103);
    private static final ShardedId FACTOR_1 = of(1, 201);
    private static final ShardedId FACTOR_2 = of(1, 202);
    private static final ShardedId OTHER_SHARD = of(2, 999);

    /** 刚注册：只有一个 username 身份，变更集已清空（相当于从库里还原出来） */
    private static LoginAccount persisted() {
        LoginAccount account = LoginAccount.open(USER, USERNAME_ID, USERNAME_IDENTITY_IDENTIFIER);
        account.makeSaved();
        return account;
    }

    /** 在 persisted() 基础上再绑定一个手机号，并清空变更集 */
    private static LoginAccount persistedWithPhone() {
        LoginAccount account = persisted();
        account.bindIdentity(PHONE_ID, PHONE_IDENTITY_IDENTIFIER);
        account.makeSaved();
        return account;
    }

    @Nested
    @Order(1)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    @DisplayName("账号注册")
    class Open {

        @Test
        @Order(1)
        @DisplayName("注册账号并记录首个身份为新增")
        void createsAccountWithFirstIdentityAsAddedChange() {
            LoginAccount account = LoginAccount.open(USER, USERNAME_ID, USERNAME_IDENTITY_IDENTIFIER);

            assertThat(account.isNew()).isTrue();
            assertThat(account.getVersion()).isZero();
            assertThat(account.getUserId()).isEqualTo(USER);
            assertThat(account.getIdentities()).hasSize(1);
            assertThat(account.addedIdentities()).extracting(UserIdentity::getId).containsExactly(USERNAME_ID);
            assertThat(account.getFactors()).isEmpty();
            assertThat(account.hasChanges()).isTrue();

            account.makeSaved();

            assertThat(account.isNew()).isFalse();
            assertThat(account.hasChanges()).isFalse();
            assertThat(account.getVersion()).isZero();
        }

        @Test
        @Order(2)
        @DisplayName("拒绝绑定到不同分片的身份")
        void rejectsIdentityOnDifferentShard() {
            assertThatThrownBy(() -> LoginAccount.open(USER, OTHER_SHARD, USERNAME_IDENTITY_IDENTIFIER))
                    .isInstanceOf(InvalidArgumentException.class);
        }
    }

    @Nested
    @Order(2)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    @DisplayName("绑定登录身份")
    class BindIdentity {

        @Test
        @Order(1)
        @DisplayName("添加身份并记录新增变更")
        void addsIdentityAndRecordsAddedChange() {
            LoginAccount account = persisted();

            account.bindIdentity(PHONE_ID, PHONE_IDENTITY_IDENTIFIER);

            assertThat(account.getIdentities()).hasSize(2);
            assertThat(account.addedIdentities()).extracting(UserIdentity::getId).containsExactly(PHONE_ID);

            account.makeSaved();

            assertThat(account.isNew()).isFalse();
            assertThat(account.hasChanges()).isFalse();
            assertThat(account.getVersion()).isEqualTo(1);
        }

        @Test
        @Order(2)
        @DisplayName("拒绝重复的身份类型和标识")
        void rejectsDuplicateTypeAndIdentifier() {
            LoginAccount account = persistedWithPhone();

            assertThatThrownBy(() -> account.bindIdentity(EMAIL_ID, PHONE_IDENTITY_IDENTIFIER))
                    .isInstanceOf(IdentifierAlreadyBoundException.class);
            assertThat(account.getIdentities()).hasSize(2);
        }

        @Test
        @Order(3)
        @DisplayName("拒绝绑定到不同分片的身份")
        void rejectsIdentityOnDifferentShard() {
            LoginAccount account = persisted();

            assertThatThrownBy(() -> account.bindIdentity(OTHER_SHARD, PHONE_IDENTITY_IDENTIFIER))
                    .isInstanceOf(InvalidArgumentException.class);
            assertThat(account.getIdentities()).hasSize(1);
        }
    }

    @Nested
    @Order(3)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    @DisplayName("记录登录")
    class IdentityLogin {

        @Test
        @Order(1)
        @DisplayName("记录登录时间并标记身份为已修改")
        void recordLoginMarksIdentityDirty() {
            LoginAccount account = persisted();

            account.recordLogin(USERNAME_ID, NOW);

            assertThat(account.dirtyIdentities()).extracting(UserIdentity::getId).containsExactly(USERNAME_ID);
            assertThat(account.findIdentity(USERNAME_ID).orElseThrow().getLastLoginAt()).isEqualTo(NOW);
        }

        @Test
        @Order(2)
        @DisplayName("拒绝记录未知身份的登录")
        void recordLoginRejectsUnknownIdentity() {
            LoginAccount account = persisted();

            assertThatThrownBy(() -> account.recordLogin(EMAIL_ID, NOW))
                    .isInstanceOf(IdentityNotExistException.class);
        }
    }

    @Nested
    @Order(4)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    @DisplayName("解绑登录身份")
    class UnbindIdentity {

        @Test
        @Order(1)
        @DisplayName("不能解绑最后一个身份")
        void lastIdentityCannotBeUnbound() {
            LoginAccount account = persisted();

            assertThatThrownBy(() -> account.unbindIdentity(USERNAME_ID))
                    .isInstanceOf(InvalidArgumentException.class);
            assertThat(account.getIdentities()).hasSize(1);
        }

        /** 因子引用的身份不可能先于因子消失：解绑时必须连带移除引用它的因子，这是 enableFactor 不再检查身份的前提 */
        @Test
        @Order(2)
        @DisplayName("解绑身份时移除引用该身份的因子")
        void removesReferencingFactorsWhenUnbindingIdentity() {
            LoginAccount account = persistedWithPhone();
            account.addIdentityFactor(FACTOR_1, PHONE_ID, NOW);
            account.addSecretFactor(FACTOR_2, MfaFactorType.TOTP, "secret");
            account.enableFactor(FACTOR_2, NOW);
            account.makeSaved();

            account.unbindIdentity(PHONE_ID);

            assertThat(account.removedIdentities()).extracting(UserIdentity::getId).containsExactly(PHONE_ID);
            assertThat(account.removedFactors()).extracting(UserMfaFactor::getId).containsExactly(FACTOR_1);
            assertThat(account.getFactors()).extracting(UserMfaFactor::getId).containsExactly(FACTOR_2);
            // 不引用该身份的因子保持启用
            assertThat(account.enabledFactors()).extracting(UserMfaFactor::getId).containsExactly(FACTOR_2);
        }

        @Test
        @Order(3)
        @DisplayName("解绑本次新增的身份时抵消变更")
        void unbindingNewlyBoundIdentityCancelsOut() {
            LoginAccount account = persisted();
            account.bindIdentity(PHONE_ID, PHONE_IDENTITY_IDENTIFIER);

            account.unbindIdentity(PHONE_ID);

            assertThat(account.getIdentities()).hasSize(1);
            assertThat(account.hasChanges()).isFalse();
        }

        @Test
        @Order(4)
        @DisplayName("拒绝解绑未知身份")
        void unknownIdentityIsRejected() {
            LoginAccount account = persistedWithPhone();

            assertThatThrownBy(() -> account.unbindIdentity(EMAIL_ID))
                    .isInstanceOf(IdentityNotExistException.class);
        }
    }

    @Nested
    @Order(5)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    @DisplayName("身份关联的二次验证因子")
    class IdentityFactors {

        @Test
        @Order(1)
        @DisplayName("手机号身份创建后因子立即启用")
        void phoneIdentityFactorIsCreatedEnabled() {
            LoginAccount account = persistedWithPhone();

            UserMfaFactor factor = account.addIdentityFactor(FACTOR_1, PHONE_ID, NOW);

            assertThat(factor.getType()).isEqualTo(MfaFactorType.SMS);
            assertThat(factor.getIdentityId()).isEqualTo(PHONE_ID);
            assertThat(factor.getSecretEncrypted()).isNull();
            assertThat(factor.getStatus()).isEqualTo(MfaFactorStatus.ENABLED);
            assertThat(factor.getVerifiedAt()).isEqualTo(NOW);
            assertThat(account.requiresMfa()).isTrue();
        }

        /** 创建即启用：变更集里只有一条新增，不会再多出一条"修改" */
        @Test
        @Order(2)
        @DisplayName("新建因子只记录为新增变更")
        void createdFactorIsRecordedAsSingleAddedChange() {
            LoginAccount account = persistedWithPhone();

            account.addIdentityFactor(FACTOR_1, PHONE_ID, NOW);

            assertThat(account.addedFactors()).extracting(UserMfaFactor::getId).containsExactly(FACTOR_1);
            assertThat(account.dirtyFactors()).isEmpty();
        }

        @Test
        @Order(3)
        @DisplayName("用户名身份不能用于创建身份因子")
        void usernameIdentityCannotBeUsedForIdentityFactor() {
            LoginAccount account = persisted();

            assertThatThrownBy(() -> account.addIdentityFactor(FACTOR_1, USERNAME_ID, NOW))
                    .isInstanceOf(InvalidArgumentException.class);
            assertThat(account.getFactors()).isEmpty();
            assertThat(account.hasChanges()).isFalse();
        }

        @Test
        @Order(4)
        @DisplayName("拒绝为未知身份创建因子")
        void rejectsUnknownIdentity() {
            LoginAccount account = persisted();

            assertThatThrownBy(() -> account.addIdentityFactor(FACTOR_1, EMAIL_ID, NOW))
                    .isInstanceOf(IdentityNotExistException.class);
            assertThat(account.getFactors()).isEmpty();
        }

        @Test
        @Order(5)
        @DisplayName("同一身份不能有多个启用因子，停用后可以再次添加")
        void rejectsSecondActiveFactorOnSameIdentityButAllowsAfterDisable() {
            LoginAccount account = persistedWithPhone();
            account.addIdentityFactor(FACTOR_1, PHONE_ID, NOW);

            assertThatThrownBy(() -> account.addIdentityFactor(FACTOR_2, PHONE_ID, NOW))
                    .isInstanceOf(InvalidStatusException.class);

            account.disableFactor(FACTOR_1);
            assertThat(account.addIdentityFactor(FACTOR_2, PHONE_ID, NOW).getId()).isEqualTo(FACTOR_2);
        }

        @Test
        @Order(6)
        @DisplayName("已停用的身份因子可以重新启用")
        void disabledIdentityFactorCanBeEnabledAgain() {
            LoginAccount account = persistedWithPhone();
            account.addIdentityFactor(FACTOR_1, PHONE_ID, NOW);
            account.disableFactor(FACTOR_1);
            account.makeSaved();

            account.enableFactor(FACTOR_1, NOW.plusSeconds(60));

            assertThat(account.dirtyFactors()).extracting(UserMfaFactor::getId).containsExactly(FACTOR_1);
            assertThat(account.dirtyFactors().getFirst().getStatus()).isEqualTo(MfaFactorStatus.ENABLED);
            assertThat(account.requiresMfa()).isTrue();
        }

        @Test
        @Order(7)
        @DisplayName("身份解绑后其关联因子不可再用")
        void factorIsGoneAfterItsIdentityWasUnbound() {
            LoginAccount account = persistedWithPhone();
            account.addIdentityFactor(FACTOR_1, PHONE_ID, NOW);

            account.unbindIdentity(PHONE_ID);

            assertThat(account.getFactors()).isEmpty();
            assertThatThrownBy(() -> account.enableFactor(FACTOR_1, NOW))
                    .isInstanceOf(MfaFactorNotExistException.class);
        }
    }

    @Nested
    @Order(6)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    @DisplayName("密钥型二次验证因子")
    class SecretFactors {

        @Test
        @Order(1)
        @DisplayName("添加待验证的 TOTP 因子")
        void addsTotpFactorPending() {
            LoginAccount account = persisted();

            UserMfaFactor factor = account.addSecretFactor(FACTOR_1, MfaFactorType.TOTP, "encrypted");

            assertThat(factor.getSecretEncrypted()).isEqualTo("encrypted");
            assertThat(factor.getIdentityId()).isNull();
            assertThat(factor.getStatus()).isEqualTo(MfaFactorStatus.PENDING);
            assertThat(account.requiresMfa()).isFalse();
        }

        @Test
        @Order(2)
        @DisplayName("短信和邮箱因子必须关联身份")
        void smsAndEmailMustUseIdentityFactor() {
            LoginAccount account = persisted();

            assertThatThrownBy(() -> account.addSecretFactor(FACTOR_1, MfaFactorType.SMS, "x"))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @Order(3)
        @DisplayName("拒绝使用不同分片的因子 ID")
        void rejectsFactorIdOnDifferentShard() {
            LoginAccount account = persisted();

            assertThatThrownBy(() -> account.addSecretFactor(OTHER_SHARD, MfaFactorType.TOTP, "x"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @Order(7)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    @DisplayName("二次验证因子生命周期")
    class FactorLifecycle {

        @Test
        @Order(1)
        @DisplayName("启用因子时更新状态并标记为已修改")
        void enableSetsStatusVerifiedAtAndMarksDirty() {
            LoginAccount account = persisted();
            account.addSecretFactor(FACTOR_1, MfaFactorType.TOTP, "s");
            account.makeSaved();

            account.enableFactor(FACTOR_1, NOW);

            UserMfaFactor factor = account.dirtyFactors().getFirst();
            assertThat(factor.getStatus()).isEqualTo(MfaFactorStatus.ENABLED);
            assertThat(factor.getVerifiedAt()).isEqualTo(NOW);
            assertThat(account.requiresMfa()).isTrue();
        }

        @Test
        @Order(2)
        @DisplayName("重复启用已启用因子不产生变更")
        void enablingAlreadyEnabledFactorIsNotAChange() {
            LoginAccount account = persistedWithPhone();
            account.addIdentityFactor(FACTOR_1, PHONE_ID, NOW);
            account.makeSaved();

            account.enableFactor(FACTOR_1, NOW.plusSeconds(60));

            assertThat(account.hasChanges()).isFalse();
        }

        @Test
        @Order(3)
        @DisplayName("只有启用的因子才要求二次验证")
        void requiresMfaOnlyCountsEnabledFactors() {
            LoginAccount account = persisted();
            account.addSecretFactor(FACTOR_1, MfaFactorType.TOTP, "s");
            assertThat(account.requiresMfa()).isFalse();

            account.enableFactor(FACTOR_1, NOW);
            assertThat(account.requiresMfa()).isTrue();

            account.disableFactor(FACTOR_1);
            assertThat(account.requiresMfa()).isFalse();
            assertThat(account.enabledFactors()).isEmpty();
        }

        @Test
        @Order(4)
        @DisplayName("重复停用已停用因子不产生变更")
        void disablingAlreadyDisabledFactorIsNotAChange() {
            LoginAccount account = persisted();
            account.addSecretFactor(FACTOR_1, MfaFactorType.TOTP, "s");
            account.disableFactor(FACTOR_1);
            account.makeSaved();

            account.disableFactor(FACTOR_1);

            assertThat(account.hasChanges()).isFalse();
        }

        @Test
        @Order(5)
        @DisplayName("记录因子使用时间并标记为已修改")
        void recordFactorUsedMarksDirty() {
            LoginAccount account = persisted();
            account.addSecretFactor(FACTOR_1, MfaFactorType.TOTP, "s");
            account.makeSaved();

            account.recordFactorUsed(FACTOR_1, NOW);

            assertThat(account.dirtyFactors()).extracting(UserMfaFactor::getId).containsExactly(FACTOR_1);
            assertThat(account.dirtyFactors().getFirst().getLastUsedAt()).isEqualTo(NOW);
        }

        @Test
        @Order(6)
        @DisplayName("移除因子并记录删除变更")
        void removeFactorRecordsRemovedChange() {
            LoginAccount account = persisted();
            account.addSecretFactor(FACTOR_1, MfaFactorType.TOTP, "s");
            account.makeSaved();

            account.removeFactor(FACTOR_1);

            assertThat(account.getFactors()).isEmpty();
            assertThat(account.removedFactors()).extracting(UserMfaFactor::getId).containsExactly(FACTOR_1);
        }

        @Test
        @Order(7)
        @DisplayName("拒绝操作未知因子")
        void unknownFactorIsRejected() {
            LoginAccount account = persisted();

            assertThatThrownBy(() -> account.enableFactor(FACTOR_1, NOW))
                    .isInstanceOf(MfaFactorNotExistException.class);
        }
    }

    @Nested
    @Order(8)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    @DisplayName("注销账号")
    class Close {

        @Test
        @Order(1)
        @DisplayName("注销时移除所有因子和身份")
        void removesAllFactorsAndIdentities() {
            LoginAccount account = persistedWithPhone();
            account.addIdentityFactor(FACTOR_1, PHONE_ID, NOW);
            account.addSecretFactor(FACTOR_2, MfaFactorType.TOTP, "s");
            account.makeSaved();

            account.close();

            assertThat(account.getIdentities()).isEmpty();
            assertThat(account.getFactors()).isEmpty();
            assertThat(account.removedFactors()).extracting(UserMfaFactor::getId)
                    .containsExactlyInAnyOrder(FACTOR_1, FACTOR_2);
            assertThat(account.removedIdentities()).extracting(UserIdentity::getId)
                    .containsExactlyInAnyOrder(USERNAME_ID, PHONE_ID);
        }

        @Test
        @Order(2)
        @DisplayName("注销从未保存的账号不产生变更")
        void closingNeverPersistedAccountLeavesNoChanges() {
            LoginAccount account = LoginAccount.open(USER, USERNAME_ID, USERNAME_IDENTITY_IDENTIFIER);

            account.close();

            assertThat(account.hasChanges()).isFalse();
        }
    }

    @Nested
    @Order(9)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    @DisplayName("变更跟踪")
    class ChangeTracking {

        @Test
        @Order(1)
        @DisplayName("还原的账号没有待保存变更")
        void reconstitutedAccountHasNoChanges() {
            assertThat(persisted().hasChanges()).isFalse();
        }

        @Test
        @Order(2)
        @DisplayName("保存成功后清空所有变更集")
        void makeSavedEmptiesAllChangeSets() {
            LoginAccount account = persisted();
            account.bindIdentity(PHONE_ID, PHONE_IDENTITY_IDENTIFIER);
            account.recordLogin(USERNAME_ID, NOW);
            account.addSecretFactor(FACTOR_1, MfaFactorType.TOTP, "s");

            account.makeSaved();

            assertThat(account.hasChanges()).isFalse();
            assertThat(account.addedIdentities()).isEmpty();
            assertThat(account.dirtyIdentities()).isEmpty();
            assertThat(account.addedFactors()).isEmpty();
        }
    }
}