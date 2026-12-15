package org.resume.paymentservice.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.tags.Tag;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.resume.paymentservice.constants.SecurityConstants.COOKIE_NAME;

/**
 * Настраивает описание API и схему аутентификации для Swagger UI.
 */
@Configuration
public class OpenApiConfig {

    private static final String API_TITLE = "Payment Service API";
    private static final String API_VERSION = "1.0.0";
    private static final String CONTACT_NAME = "Vladimir — GitHub";
    private static final String CONTACT_URL = "https://github.com/Vldr22/PaymentService";
    private static final String DESCRIPTION_RESOURCE = "swagger-description.md";
    private static final String SECURITY_SCHEME_NAME = "cookieAuth";
    private static final String JWT_DESCRIPTION = "JWT в HttpOnly cookie, которую сервер устанавливает после входа.";

    @Bean
    public OpenAPI openAPI() throws IOException {
        String description = new ClassPathResource(DESCRIPTION_RESOURCE)
                .getContentAsString(StandardCharsets.UTF_8);

        return new OpenAPI()
                .info(new Info()
                        .title(API_TITLE)
                        .description(description)
                        .version(API_VERSION)
                        .contact(new Contact()
                                .name(CONTACT_NAME)
                                .url(CONTACT_URL)))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME))
                .components(new Components()
                        .addSecuritySchemes(SECURITY_SCHEME_NAME, new SecurityScheme()
                                .name(COOKIE_NAME)
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.COOKIE)
                                .description(JWT_DESCRIPTION)))
                .tags(List.of(
                        new Tag().name("Auth").description("Регистрация и SMS верификация клиентов, вход сотрудников, выход"),
                        new Tag().name("Payments").description("Создание, подтверждение и возврат Stripe платежей"),
                        new Tag().name("Cards").description("Управление сохранёнными платёжными методами"),
                        new Tag().name("Subscriptions").description("Создание и управление подписками, история списаний"),
                        new Tag().name("Staff").description("Управление аккаунтом сотрудников (смена пароля)"),
                        new Tag().name("Support").description("Обработка заявок на возврат средств"),
                        new Tag().name("Admin").description("Регистрация и управление сотрудниками — только для администратора"),
                        new Tag().name("Webhook").description("Обработка входящих событий от Stripe")
                ));
    }

}
