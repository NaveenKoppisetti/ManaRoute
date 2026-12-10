package com.manaroute.driver;

import com.manaroute.driver.DriverManagementDtos.AvailabilityRequest;
import com.manaroute.driver.DriverManagementDtos.DriverResponse;
import com.manaroute.identity.CurrentAccountAuthentication.Principal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DriverManagementController {

    public static final String PROFILE = "/api/v1/drivers/me";
    public static final String AVAILABILITY = PROFILE + "/availability";

    private final DriverManagementService drivers;

    DriverManagementController(DriverManagementService drivers) {
        this.drivers = drivers;
    }

    @GetMapping(PROFILE)
    DriverResponse profile(@AuthenticationPrincipal Principal principal) {
        return drivers.profile(principal.userId());
    }

    @PatchMapping(AVAILABILITY)
    DriverResponse changeAvailability(@AuthenticationPrincipal Principal principal,
                                      @Valid @RequestBody AvailabilityRequest request) {
        return drivers.changeAvailability(principal.userId(), request.available());
    }
}
