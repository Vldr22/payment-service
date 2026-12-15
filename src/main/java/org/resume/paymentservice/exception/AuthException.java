package org.resume.paymentservice.exception;

import org.resume.paymentservice.constants.ErrorMessages;

/**
 * Обозначает неверные учётные данные или необходимость сменить пароль при входе.
 */
public class AuthException extends RuntimeException {
    private AuthException(String message) {
        super(message);
    }

    public static AuthException invalidCredentials() {
        return new AuthException(ErrorMessages.INVALID_CREDENTIALS);
    }

    public static AuthException passwordChangeRequired() {
        return new AuthException(ErrorMessages.PASSWORD_CHANGE_REQUIRED);
    }
}
