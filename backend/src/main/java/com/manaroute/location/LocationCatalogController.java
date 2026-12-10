package com.manaroute.location;

import java.net.URI;
import java.util.Set;

import com.manaroute.admin.AdminInput;
import com.manaroute.admin.AdminPage;
import com.manaroute.common.api.CatalogRequest;
import com.manaroute.common.persistence.CatalogValues;
import com.manaroute.identity.CurrentAccountAuthentication.Principal;
import com.manaroute.location.LocationCatalogDtos.CreateLocation;
import com.manaroute.location.LocationCatalogDtos.LocationResponse;
import com.manaroute.location.LocationCatalogDtos.UpdateLocation;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LocationCatalogController {

    public static final String LOCATIONS = "/api/v1/locations";
    public static final String LOCATION = LOCATIONS + "/{id}";
    public static final String ADMIN_LOCATIONS = "/api/v1/admin/locations";
    public static final String ADMIN_LOCATION = ADMIN_LOCATIONS + "/{id}";

    private final LocationCatalogService locations;

    LocationCatalogController(LocationCatalogService locations) {
        this.locations = locations;
    }

    @GetMapping(LOCATIONS)
    ResponseEntity<AdminPage<LocationResponse>> list(@AuthenticationPrincipal Principal actor,
                                                     @RequestParam MultiValueMap<String, String> query) {
        boolean includeInactive = CatalogRequest.includeInactive(query, actor);
        var page = AdminInput.page(query, Set.of("includeInactive", "search"));
        String search = query.containsKey("search") ? CatalogRequest.validate(() ->
                CatalogValues.requiredText(query.getFirst("search"), "search")) : null;
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(locations.list(includeInactive, search, page));
    }

    @GetMapping(LOCATION)
    ResponseEntity<LocationResponse> get(@AuthenticationPrincipal Principal actor, @PathVariable String id,
                                         @RequestParam MultiValueMap<String, String> query) {
        CatalogRequest.noQuery(query);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(locations.get(AdminInput.id(id), CatalogRequest.isAdministrator(actor)));
    }

    @PostMapping(ADMIN_LOCATIONS)
    ResponseEntity<LocationResponse> create(@AuthenticationPrincipal Principal actor, @RequestBody CreateLocation request,
                                            @RequestParam MultiValueMap<String, String> query) {
        CatalogRequest.noQuery(query);
        var response = locations.create(actor.userId(), request.location());
        return ResponseEntity.created(URI.create(LOCATIONS + "/" + response.locationId())).body(response);
    }

    @PatchMapping(ADMIN_LOCATION)
    LocationResponse update(@AuthenticationPrincipal Principal actor, @PathVariable String id,
                            @RequestBody UpdateLocation request, @RequestParam MultiValueMap<String, String> query) {
        CatalogRequest.noQuery(query);
        request.validate();
        return locations.update(actor.userId(), AdminInput.id(id), request);
    }
}
