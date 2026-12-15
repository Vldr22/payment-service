package org.resume.paymentservice.service.verification;

import lombok.RequiredArgsConstructor;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.resume.paymentservice.exception.VerificationException;
import org.resume.paymentservice.properties.VerificationProperties;
import org.resume.paymentservice.utils.CodeGenerator;
import org.springframework.stereotype.Service;

import java.time.Duration;

import static org.resume.paymentservice.constants.VerificationConstants.*;

/**
 * Выдаёт и проверяет одноразовые SMS-коды с ограничением числа попыток.
 */
@Service
@RequiredArgsConstructor
public class VerificationCodeService {

    private final RedissonClient redissonClient;
    private final VerificationProperties verificationProperties;
    private final SmsSender smsSender;

    /**
     * Выдаёт новый код и отправляет его получателю.
     */
    public void sendCode(String recipient) {
        requireNotLocked(recipient);

        String code = CodeGenerator.generateVerificationCode();
        getCodeBucket(recipient).set(code, Duration.ofSeconds(verificationProperties.getCodeTtlSeconds()));

        smsSender.send(recipient, String.format(CODE_MESSAGE_FORMAT, code));
    }

    /**
     * Погашает код только при совпадении с прочитанным значением.
     * Уже использованный или заменённый код считается истёкшим.
     */
    public void verifyCode(String recipient, String code) {
        requireNotLocked(recipient);

        RBucket<String> bucket = getCodeBucket(recipient);
        String storedCode = bucket.get();

        if (storedCode == null) {
            throw VerificationException.smsCodeExpired(recipient);
        }

        if (!storedCode.equals(code)) {
            registerFailedAttempt(recipient, bucket, storedCode);
            throw VerificationException.smsCodeInvalid(recipient);
        }

        if (!bucket.compareAndSet(storedCode, null)) {
            throw VerificationException.smsCodeExpired(recipient);
        }

        getAttemptsCounter(recipient).delete();
    }

    private void requireNotLocked(String recipient) {
        if (getAttemptsCounter(recipient).get() >= verificationProperties.getMaxAttempts()) {
            throw VerificationException.smsCodeAttemptsExceeded(recipient);
        }
    }

    private void registerFailedAttempt(String recipient, RBucket<String> bucket, String storedCode) {
        RAtomicLong attempts = getAttemptsCounter(recipient);
        long failed = attempts.incrementAndGet();
        attempts.expire(Duration.ofMinutes(verificationProperties.getLockoutMinutes()));

        if (failed >= verificationProperties.getMaxAttempts()) {
            bucket.compareAndSet(storedCode, null);
        }
    }

    private RBucket<String> getCodeBucket(String recipient) {
        return redissonClient.getBucket(String.format("%s%s", CODE_PREFIX, recipient));
    }

    private RAtomicLong getAttemptsCounter(String recipient) {
        return redissonClient.getAtomicLong(String.format("%s%s", ATTEMPTS_PREFIX, recipient));
    }

}
