package net.skycomposer.moneytrail.service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/** Money Trail's service: one instance of one release, behind the deployment's proxy, in front of the gateways. */
@SpringBootApplication
@EnableConfigurationProperties(MoneyTrailProperties.class)
public class MoneyTrailService {
    /** @param arguments Spring Boot's arguments */
    public static void main(final String[] arguments) {
        SpringApplication.run(MoneyTrailService.class, arguments);
    }
}
