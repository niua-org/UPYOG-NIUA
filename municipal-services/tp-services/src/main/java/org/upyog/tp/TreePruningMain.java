package org.upyog.tp;

import org.egov.tracer.config.TracerConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;

/**
 * Entry point for the Tree Pruning Services Spring Boot application.
 *
 * Configures component scanning across {@code org.upyog.tp} packages and imports
 * {@link TracerConfiguration} for distributed tracing and error handling.
 */
@Import({ TracerConfiguration.class })
@SpringBootApplication
@ComponentScan(basePackages = { "org.upyog.tp", "org.upyog.tp.web.controllers" , "org.upyog.tp.config"})
public class TreePruningMain {

    /**
     * Bootstraps the Tree Pruning Services application.
     *
     * @param args command-line arguments passed to the Spring Boot application
     */
    public static void main(String[] args) {
        SpringApplication.run(TreePruningMain.class, args);
    }

}
