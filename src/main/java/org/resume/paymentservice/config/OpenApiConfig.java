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

/**
 * Настраивает описание API и схему аутентификации для Swagger UI.
 */
@Configuration
public class OpenApiConfig {

    private static final String DESCRIPTION_RESOURCE = "swagger-description.md";

    @Bean
    public OpenAPI openAPI() throws IOException {
        String description = new ClassPathResource(DESCRIPTION_RESOURCE)
                .getContentAsString(StandardCharsets.UTF_8);

        return new OpenAPI()
                .info(new Info()
                        .title("Payment Service API")
                        .description(description)
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("Vladimir — GitHub")
                                .url("https://github.com/Vldr22/PaymentService")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .name("bearerAuth")
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("JWT токен, полученный через SMS верификацию для клиента или через email + пароль для сотрудника")))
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
