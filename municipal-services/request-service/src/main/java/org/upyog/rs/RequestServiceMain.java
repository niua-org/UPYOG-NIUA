package org.upyog.rs;


import org.egov.tracer.config.TracerConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;

/**
 * Entry point for the Citizen Request Service Spring Boot application.
 *
 * <p>Bootstraps the microservice, imports {@link TracerConfiguration} for distributed
 * request tracing, and scans controller, service, repository, and configuration packages.</p>
 */
@Import({ TracerConfiguration.class })
@SpringBootApplication
@ComponentScan(basePackages = { "org.upyog.rs", "org.upyog.rs.web.controllers" , "org.upyog.rs.config"})
public class RequestServiceMain {


    /**
     * Launches the Spring Boot application.
     *
     * @param args command-line arguments passed to the application
     */
    public static void main(String[] args) {
        SpringApplication.run(RequestServiceMain.class, args);
    }

}
