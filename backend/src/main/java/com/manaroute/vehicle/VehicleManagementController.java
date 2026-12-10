package com.manaroute.vehicle;

import java.util.List;
import java.util.regex.Pattern;

import com.manaroute.common.api.ApiFailure;
import com.manaroute.identity.CurrentAccountAuthentication.Principal;
import com.manaroute.vehicle.VehicleManagementDtos.CreateRequest;
import com.manaroute.vehicle.VehicleManagementDtos.PatchRequest;
import com.manaroute.vehicle.VehicleManagementDtos.VehicleResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class VehicleManagementController {

    public static final String VEHICLES = "/api/v1/drivers/me/vehicles";
    public static final String VEHICLE = VEHICLES + "/{id}";

    private static final Pattern DECIMAL_ID = Pattern.compile("[1-9][0-9]{0,18}");
    private static final String MAXIMUM_ID = Long.toString(Long.MAX_VALUE);

    private final VehicleManagementService vehicles;

    VehicleManagementController(VehicleManagementService vehicles) {
        this.vehicles = vehicles;
    }

    @GetMapping(VEHICLES)
    List<VehicleResponse> list(@AuthenticationPrincipal Principal principal) {
        return vehicles.list(principal.userId());
    }

    @PostMapping(VEHICLES)
    @ResponseStatus(HttpStatus.CREATED)
    VehicleResponse create(@AuthenticationPrincipal Principal principal, @Valid @RequestBody CreateRequest request) {
        return vehicles.create(principal.userId(), request);
    }

    @PatchMapping(VEHICLE)
    VehicleResponse edit(@AuthenticationPrincipal Principal principal, @PathVariable String id,
                         @Valid @RequestBody PatchRequest request) {
        if (!DECIMAL_ID.matcher(id).matches() || (id.length() == MAXIMUM_ID.length() && id.compareTo(MAXIMUM_ID) > 0)) {
            throw ApiFailure.validation();
        }
        return vehicles.edit(principal.userId(), Long.parseLong(id), request);
    }
}
