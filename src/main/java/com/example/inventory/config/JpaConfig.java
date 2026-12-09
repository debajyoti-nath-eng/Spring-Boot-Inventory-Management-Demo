package com.example.inventory.config;

import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * JPA configuration.
 *
 * <p><b>Spring Data JPA feature: {@code @EnableJpaAuditing}.</b> Activates the
 * {@code AuditingEntityListener} used by {@code AuditableEntity}, so {@code @CreatedDate},
 * {@code @LastModifiedDate}, {@code @CreatedBy} and {@code @LastModifiedBy} are filled automatically.</p>
 *
 * <p>Kept in its own {@code @Configuration} class (not on the main class) so that web-only test slices
 * ({@code @WebMvcTest}) do not try to start JPA auditing; repository tests {@code @Import} it explicitly.</p>
 *
 * <p>{@code @EnableTransactionManagement} is already switched on by Spring Boot's auto-configuration; it is
 * repeated here only to make the feature visible.</p>
 */
@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing(auditorAwareRef = "auditorProvider")
@EnableTransactionManagement
public class JpaConfig {

    /** Auditor name used while the application has no authentication. */
    public static final String SYSTEM_AUDITOR = "system";

    /**
     * <b>{@link AuditorAware}</b>: tells auditing <em>who</em> is making the change.
     *
     * <p>With Spring Security this would return the name of the authenticated principal from the
     * {@code SecurityContextHolder}. This API has no login, so a fixed value is used; it is deliberately not
     * taken from a request header, because clients could then forge the audit trail.</p>
     *
     * @return the auditor provider
     */
    @Bean
    public AuditorAware<String> auditorProvider() {
        return () -> Optional.of(SYSTEM_AUDITOR);
    }
}
