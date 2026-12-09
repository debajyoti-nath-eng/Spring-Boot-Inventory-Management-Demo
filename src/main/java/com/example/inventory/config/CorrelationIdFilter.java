package com.example.inventory.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * <b>Custom correlation header</b>: {@code X-Correlation-Id}.
 *
 * <p><b>Spring feature: {@link OncePerRequestFilter}</b> registered as a {@code @Component} (Spring Boot
 * adds every {@code Filter} bean to the servlet filter chain). For each request it</p>
 * <ol>
 *   <li>reuses the caller's {@code X-Correlation-Id} if it is a safe value (letters, digits, dashes; at most
 *       64 characters), otherwise generates a UUID, so callers cannot inject arbitrary text into logs;</li>
 *   <li>stores it in the SLF4J {@link MDC} so every log line of this request prints it (see
 *       {@code logging.pattern.console});</li>
 *   <li>echoes it in the response header, and {@code GlobalExceptionHandler} adds it to error bodies.</li>
 * </ol>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    /** HTTP header carrying the correlation id. */
    public static final String HEADER = "X-Correlation-Id";
    /** MDC key used in the log pattern. */
    public static final String MDC_KEY = "correlationId";

    private static final Pattern SAFE_ID = Pattern.compile("^[A-Za-z0-9-]{1,64}$");

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String incoming = request.getHeader(HEADER);
        String correlationId = incoming != null && SAFE_ID.matcher(incoming).matches()
                ? incoming
                : UUID.randomUUID().toString();
        MDC.put(MDC_KEY, correlationId);
        response.setHeader(HEADER, correlationId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);   // threads are pooled: never leak the id into the next request
        }
    }
}
