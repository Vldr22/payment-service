package org.resume.paymentservice.properties;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Настройки JWT-аутентификации.
 */
@Getter
@Validated
@RequiredArgsConstructor
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    @NotBlank(message = "JWT secret key is required")
    private final String secretKey;

    @Positive(message = "JWT expiration must be positive")
    private final long expirationSeconds;

    private final boolean cookieSecure;

}
