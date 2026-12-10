package com.manaroute.driver;

import java.util.Set;

import com.manaroute.admin.AdminInput;
import com.manaroute.admin.AdminPage;
import com.manaroute.driver.DriverManagementDtos.DriverResponse;
import com.manaroute.identity.CurrentAccountAuthentication.Principal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminDriverController {

    public static final String DRIVERS = "/api/v1/admin/drivers";
    public static final String APPROVAL = DRIVERS + "/{id}/approval";

    private final AdminDriverService drivers;

    AdminDriverController(AdminDriverService drivers) {
        this.drivers = drivers;
    }

    @GetMapping(DRIVERS)
    AdminPage<DriverResponse> list(@RequestParam MultiValueMap<String, String> query) {
        var page = AdminInput.page(query, Set.of("approvalStatus"));
        var status = AdminInput.enumValue(ApprovalStatus.class, query.getFirst("approvalStatus"));
        return drivers.list(status, page);
    }

    @PatchMapping(APPROVAL)
    DriverResponse review(@AuthenticationPrincipal Principal administrator, @PathVariable String id,
                          @RequestBody ApprovalRequest request) {
        return drivers.review(administrator.userId(), AdminInput.id(id),
                AdminInput.enumValue(ApprovalStatus.class, request.approvalStatus()),
                AdminInput.reason(request.reason()), AdminInput.revision(request.expectedRevision()));
    }

    record ApprovalRequest(String approvalStatus, String reason, String expectedRevision) {
    }
}
