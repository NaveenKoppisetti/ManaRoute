package com.manaroute.identity;

import com.manaroute.ManaRouteApplication;
import com.manaroute.common.api.ApiFailure;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

public final class AdminProvisioning {

    private static final Logger log = LoggerFactory.getLogger(AdminProvisioning.class);

    private AdminProvisioning() {
    }

    public static void run() {
        try (var context = new SpringApplicationBuilder(ManaRouteApplication.class, AdminProvisioningService.class)
                .web(WebApplicationType.NONE).run("--spring.main.web-application-type=none")) {
            var result = context.getBean(AdminProvisioningService.class)
                    .provision(System.getenv("BOOTSTRAP_ADMIN_EMAIL"), System.getenv("BOOTSTRAP_ADMIN_PASSWORD"));
            if (result.created()) {
                log.info("First administrator provisioned (userId={})", result.userId());
            } else {
                log.info("First administrator already exists (userId={})", result.userId());
            }
        } catch (ApiFailure | AdminProvisioningService.ProvisioningRefused exception) {
            log.error("Administrator provisioning refused. Check operator inputs and existing account state.");
            System.exit(1);
        } catch (RuntimeException exception) {
            log.error("Administrator provisioning failed (exceptionType={}).", exception.getClass().getSimpleName());
            System.exit(1);
        }
    }
}
