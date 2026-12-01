package de.tum.cit.aet.lanyard;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Starts the Lanyard application server. */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class LanyardApplication {

    public static void main(String[] args) {
        SpringApplication.run(LanyardApplication.class, args);
    }
}
