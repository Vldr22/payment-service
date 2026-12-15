package org.resume.paymentservice.model.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

public record AddCardRequest(
        @Schema(description = "Идентификатор PaymentMethod, полученный от Stripe.js", example = "pm_1ExampleCard")
        @NotBlank(message = "Payment method ID is required")
        String paymentMethodId
) {
}
