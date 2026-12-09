package org.allright.serverprocurement.global.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.allright.serverprocurement.global.exception.ErrorResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.server.RequestPath;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ServletRequestPathUtils;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;

@Component
public class InternalTokenFilter extends OncePerRequestFilter {

    private static final PathPattern INTERNAL = PathPatternParser.defaultInstance.parse(
            "/internal/**");

    private final byte[] expected;
    private final ObjectMapper objectMapper;

    public InternalTokenFilter(@Value("${internal.token}") String token, ObjectMapper objectMapper) {

        if (token == null || token.isBlank()) {
            throw new IllegalStateException("internal.token(INTERNAL_TOKEN)이 비어 있습니다.");
        }

        this.expected = token.getBytes(StandardCharsets.UTF_8);
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        RequestPath path = ServletRequestPathUtils.parseAndCache(request);

        return !INTERNAL.matches(path.pathWithinApplication());
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain
    ) throws ServletException, IOException {

        String token = request.getHeader(AuthHeaders.INTERNAL_TOKEN);
        if (token == null || !MessageDigest.isEqual(
                expected, token.getBytes(StandardCharsets.UTF_8))) {

            var error = CommonErrorCode.UNAUTHENTICATED;

            response.setStatus(error.getStatus().value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());

            objectMapper.writeValue(response.getWriter(), new ErrorResponse(
                    error.getCode(), error.getMessage(), UUID.randomUUID().toString(), List.of()
            ));

            return;
        }

        chain.doFilter(request, response);
    }
}

