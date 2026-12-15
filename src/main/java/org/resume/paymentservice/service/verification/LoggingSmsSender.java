package org.resume.paymentservice.service.verification;

import lombok.extern.slf4j.Slf4j;
import org.resume.paymentservice.utils.PhoneUtils;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Выводит SMS в лог для ручной проверки входа в профиле dev.
 */
@Slf4j
@Component
@Profile("dev")
public class LoggingSmsSender implements SmsSender {

    /** Показывает код и последние четыре цифры номера получателя. */
    @Override
    public void send(String phone, String message) {
        log.info("Dev SMS: phone={}, message={}", PhoneUtils.mask(phone), message);
    }
}
