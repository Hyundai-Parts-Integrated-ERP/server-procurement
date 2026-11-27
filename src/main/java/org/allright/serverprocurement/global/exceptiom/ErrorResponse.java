package org.allright.serverprocurement.global.exceptiom;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

public record ErrorResponse(
        String code,
        String message,
        String traceId,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<FieldViolation> errors
) {
    public record FieldViolation(String field, String reason) {
    }
}