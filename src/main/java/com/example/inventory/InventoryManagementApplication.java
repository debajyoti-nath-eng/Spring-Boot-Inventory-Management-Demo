package com.example.inventory;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the <b>Inventory Management System</b> proof of concept.
 *
 * <p><b>Spring Boot feature: {@code @SpringBootApplication}.</b> It combines three annotations:</p>
 * <ul>
 *   <li>{@code @Configuration}: this class may declare {@code @Bean}s;</li>
 *   <li>{@code @EnableAutoConfiguration}: Spring Boot configures Tomcat, Spring MVC, the DataSource,
 *       Hibernate, Flyway, Jackson ... from the jars on the classpath and {@code application.yml};</li>
 *   <li>{@code @ComponentScan}: every {@code @Component}, {@code @Service}, {@code @Repository} and
 *       {@code @RestController} in this package and its sub-packages becomes a Spring bean.</li>
 * </ul>
 *
 * <p>Run it with {@code mvn spring-boot:run} or {@code java -jar target/spring-boot-inventory-management-*.jar}.</p>
 */
@SpringBootApplication
public class InventoryManagementApplication {

    /**
     * Starts the embedded web server and the Spring application context.
     *
     * @param args command-line arguments, e.g. {@code --server.port=8090}
     */
    public static void main(String[] args) {
        SpringApplication.run(InventoryManagementApplication.class, args);
    }
}
