package com.example.inventory.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import java.util.concurrent.TimeUnit;

/**
 * Spring MVC customisation through {@link WebMvcConfigurer}.
 *
 * <p>Publishes the RAML 1.0 specification ({@code src/main/resources/api/**}) at
 * {@code GET /api-spec/inventory-api.raml}, so API consumers and tools (API Console, mock servers, code
 * generators) can download the contract straight from the running service.</p>
 *
 * <p>Matrix variables ({@code @MatrixVariable}, e.g. {@code /products/filter;status=ACTIVE;categoryId=1})
 * need no configuration: with Spring's default {@code PathPatternParser} the {@code ;name=value} parts of a
 * path segment are kept and bound automatically.</p>
 */
@Configuration(proxyBeanMethods = false)
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/api-spec/**")
                .addResourceLocations("classpath:/api/")
                .setCacheControl(CacheControl.maxAge(1, TimeUnit.HOURS));
    }
}
