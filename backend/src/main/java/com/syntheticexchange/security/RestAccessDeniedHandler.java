package com.syntheticexchange.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.syntheticexchange.web.CorrelationIdFilter;
import com.syntheticexchange.web.error.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {
    private final ObjectMapper objectMapper;

    public RestAccessDeniedHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException accessDeniedException
    ) throws IOException {
        String correlationId = CorrelationIdFilter.get(request);
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader(CorrelationIdFilter.HEADER_NAME, correlationId);

        objectMapper.writeValue(
                response.getOutputStream(),
                ApiErrorResponse.create(
                        HttpStatus.FORBIDDEN,
                        "ACCESS_DENIED",
                        "You do not have permission to perform this operation.",
                        request,
                        null
                )
        );
    }
}
