package org.resume.paymentservice.model.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record TokenResponse(
        @Schema(description = "JWT, выданный при входе", example = "eyJhbGciOiJIUzI1NiJ9...")
        String token
) {

    @Override
    public String toString() {
        return "TokenResponse[token=***]";
    }
}
