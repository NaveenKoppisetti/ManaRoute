package com.manaroute.vehicle;

import java.util.Set;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.manaroute.admin.AdminInput;
import com.manaroute.admin.AdminPage;
import com.manaroute.common.api.ApiFailure;
import com.manaroute.identity.CurrentAccountAuthentication.Principal;
import com.manaroute.vehicle.AdminVehicleService.Review;
import com.manaroute.vehicle.VehicleManagementDtos.VehicleResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminVehicleController {

    public static final String VEHICLES = "/api/v1/admin/vehicles";
    public static final String VERIFICATION = VEHICLES + "/{id}/verification";

    private final AdminVehicleService vehicles;

    AdminVehicleController(AdminVehicleService vehicles) {
        this.vehicles = vehicles;
    }

    @GetMapping(VEHICLES)
    AdminPage<VehicleResponse> list(@RequestParam MultiValueMap<String, String> query) {
        var page = AdminInput.page(query, Set.of("driverId", "verificationStatus"));
        Long driverId = query.containsKey("driverId") ? AdminInput.id(query.getFirst("driverId")) : null;
        var status = query.containsKey("verificationStatus")
                ? AdminInput.enumValue(VerificationStatus.class, query.getFirst("verificationStatus"))
                : null;
        return vehicles.list(driverId, status, page);
    }

    @PatchMapping(VERIFICATION)
    VehicleResponse review(@AuthenticationPrincipal Principal administrator, @PathVariable String id,
                           @RequestBody VerificationRequest request) {
        long vehicleId = AdminInput.id(id);
        var status = request.verificationStatus == null ? null
                : AdminInput.enumValue(VerificationStatus.class, request.verificationStatus);
        Integer capacity = request.verifiedPassengerCapacity;
        boolean verifies = status == VerificationStatus.VERIFIED;
        if ((status == null && request.administrativeHold == null) || verifies != (capacity != null)
                || (capacity != null && capacity <= 0)) {
            throw ApiFailure.validation();
        }
        var review = new Review(status, capacity, request.administrativeHold, AdminInput.reason(request.reason),
                AdminInput.revision(request.expectedRevision));
        return vehicles.review(administrator.userId(), vehicleId, review);
    }

    static final class VerificationRequest {

        @JsonSetter(nulls = Nulls.FAIL)
        private String verificationStatus;

        @JsonSetter(nulls = Nulls.FAIL)
        private Integer verifiedPassengerCapacity;

        @JsonSetter(nulls = Nulls.FAIL)
        private Boolean administrativeHold;

        @JsonSetter
        private String reason;

        @JsonSetter
        private String expectedRevision;
    }
}
