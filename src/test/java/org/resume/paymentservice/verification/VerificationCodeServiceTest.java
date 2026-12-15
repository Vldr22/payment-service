package org.resume.paymentservice.verification;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.resume.paymentservice.exception.VerificationException;
import org.resume.paymentservice.properties.VerificationProperties;
import org.resume.paymentservice.service.verification.SmsSender;
import org.resume.paymentservice.service.verification.VerificationCodeService;
import org.resume.paymentservice.constants.ErrorMessages;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("VerificationCodeService - выдача и проверка кодов верификации")
class VerificationCodeServiceTest {

    private static final String PHONE = "+79001234567";
    private static final String VALID_CODE = "123456";
    private static final String BUCKET_KEY = "verification:" + PHONE;
    private static final String ATTEMPTS_KEY = "verification:attempts:" + PHONE;

    private static final int CODE_TTL_SECONDS = 120;
    private static final int MAX_ATTEMPTS = 3;
    private static final int LOCKOUT_MINUTES = 15;

    @Mock
    private RedissonClient redissonClient;

    @Mock
    private RBucket<String> bucket;

    @Mock
    private RAtomicLong attempts;

    @Mock
    private SmsSender smsSender;

    private VerificationCodeService verificationCodeService;

    @BeforeEach
    void setUp() {
        VerificationProperties properties = new VerificationProperties(
                CODE_TTL_SECONDS, MAX_ATTEMPTS, LOCKOUT_MINUTES);

        verificationCodeService = new VerificationCodeService(redissonClient, properties, smsSender);

        when(redissonClient.getAtomicLong(ATTEMPTS_KEY)).thenReturn(attempts);
    }

    @Test
    @DisplayName("Сохраняет SMS-код в Redis с ограниченным сроком действия")
    void sendCode_shouldStoreCodeWithTtl_whenRecipientIsNotLocked() {
        // given
        givenBucket();

        // when
        verificationCodeService.sendCode(PHONE);

        // then
        verify(bucket).set(anyString(), eq(Duration.ofSeconds(CODE_TTL_SECONDS)));
    }

    @Test
    @DisplayName("Передаёт SMS-код и номер получателя отправителю")
    void sendCode_shouldSendCodeToRecipient_whenRecipientIsNotLocked() {
        // given
        givenBucket();

        // when
        verificationCodeService.sendCode(PHONE);

        // then
        verify(smsSender).send(eq(PHONE), anyString());
    }

    @Test
    @DisplayName("Запрещает выдачу кода при исчерпании попыток")
    void sendCode_shouldRejectNewCode_whenAttemptsAreExhausted() {
        // given
        when(attempts.get()).thenReturn((long) MAX_ATTEMPTS);

        // when / then
        assertThatThrownBy(() -> verificationCodeService.sendCode(PHONE))
                .isInstanceOf(VerificationException.class);

        verify(smsSender, never()).send(anyString(), anyString());
    }

    @Test
    @DisplayName("Успешное погашение кода сбрасывает счётчик попыток")
    void verifyCode_shouldClearAttempts_whenCodeConsumed() {
        // given
        givenBucket();
        when(bucket.get()).thenReturn(VALID_CODE);
        when(bucket.compareAndSet(VALID_CODE, null)).thenReturn(true);

        // when
        verificationCodeService.verifyCode(PHONE, VALID_CODE);

        // then
        verify(attempts).delete();
    }

    @Test
    @DisplayName("Из двух запросов, прочитавших один код, проходит только первый")
    void verifyCode_shouldRejectSecondRequest_whenBothReadSameCode() {
        // given
        givenBucket();
        when(bucket.get()).thenReturn(VALID_CODE);
        when(bucket.compareAndSet(VALID_CODE, null)).thenReturn(true, false);

        // when
        verificationCodeService.verifyCode(PHONE, VALID_CODE);

        // then
        assertThatThrownBy(() -> verificationCodeService.verifyCode(PHONE, VALID_CODE))
                .isInstanceOf(VerificationException.class)
                .hasMessage(ErrorMessages.SMS_CODE_EXPIRED + PHONE);
        verify(attempts).delete();
        verify(attempts, never()).incrementAndGet();
        verify(bucket, never()).delete();
    }

    @Test
    @DisplayName("Отклоняет истёкший код")
    void verifyCode_shouldRejectCode_whenCodeHasExpired() {
        // given
        givenBucket();
        when(bucket.get()).thenReturn(null);

        // when / then
        assertThatThrownBy(() -> verificationCodeService.verifyCode(PHONE, VALID_CODE))
                .isInstanceOf(VerificationException.class);
    }

    @Test
    @DisplayName("Учитывает попытку ввода неверного кода")
    void verifyCode_shouldCountFailedAttempt_whenCodeDoesNotMatch() {
        // given
        givenBucket();
        when(bucket.get()).thenReturn("999999");

        // when / then
        assertThatThrownBy(() -> verificationCodeService.verifyCode(PHONE, VALID_CODE))
                .isInstanceOf(VerificationException.class);

        verify(attempts).incrementAndGet();
        verify(attempts).expire(Duration.ofMinutes(LOCKOUT_MINUTES));
    }

    @Test
    @DisplayName("При исчерпании попыток погашается только проверенный код")
    void verifyCode_shouldExpireOnlyCheckedCode_whenLastAttemptFailed() {
        // given
        givenBucket();
        when(bucket.get()).thenReturn(VALID_CODE);
        when(attempts.incrementAndGet()).thenReturn((long) MAX_ATTEMPTS);

        // when / then
        assertThatThrownBy(() -> verificationCodeService.verifyCode(PHONE, "999999"))
                .isInstanceOf(VerificationException.class);

        verify(bucket).compareAndSet(VALID_CODE, null);
        verify(bucket, never()).delete();
    }

    @Test
    @DisplayName("Блокирует проверку кода при исчерпании попыток")
    void verifyCode_shouldRejectVerification_whenAttemptsAreExhausted() {
        // given
        when(attempts.get()).thenReturn((long) MAX_ATTEMPTS);

        // when / then
        assertThatThrownBy(() -> verificationCodeService.verifyCode(PHONE, VALID_CODE))
                .isInstanceOf(VerificationException.class);

        verify(bucket, never()).get();
    }

    private void givenBucket() {
        when(redissonClient.<String>getBucket(BUCKET_KEY)).thenReturn(bucket);
    }

}
