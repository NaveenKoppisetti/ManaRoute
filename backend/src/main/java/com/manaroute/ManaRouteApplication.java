package com.manaroute;

import com.manaroute.identity.AdminProvisioning;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
public class ManaRouteApplication {

    public static void main(String[] args) {
        if (args.length == 1 && "provision-first-admin".equals(args[0])) {
            AdminProvisioning.run();
            return;
        }
        SpringApplication.run(ManaRouteApplication.class, args);
    }
}
