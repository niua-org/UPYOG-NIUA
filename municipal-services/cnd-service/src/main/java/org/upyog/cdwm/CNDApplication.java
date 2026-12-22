package org.upyog.cdwm;


import org.egov.tracer.config.TracerConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;

/**
 * Entry point for the Construction and Demolition (CND) Waste Management microservice.
 *
 * Bootstraps the Spring Boot application context, imports eGov tracer configuration,
 * and scans the {@code org.upyog.cdwm} packages for controllers, services, repositories, and configs.
 */
@Import({ TracerConfiguration.class })
@SpringBootApplication
@ComponentScan(basePackages = { "org.upyog.cdwm", "org.upyog.cdwm.web.controllers" , "org.upyog.cdwm.config"})
public class CNDApplication {


    /**
     * Launches the CND Waste Management Spring Boot application.
     *
     * @param args command-line arguments passed to the application
     */
    public static void main(String[] args) {
        SpringApplication.run(CNDApplication.class, args);
    }

}
