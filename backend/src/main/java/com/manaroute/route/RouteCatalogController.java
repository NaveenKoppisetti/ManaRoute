package com.manaroute.route;

import java.net.URI;
import java.util.Set;

import com.manaroute.admin.AdminInput;
import com.manaroute.admin.AdminPage;
import com.manaroute.common.api.ApiFailure;
import com.manaroute.common.api.CatalogRequest;
import com.manaroute.identity.CurrentAccountAuthentication.Principal;
import com.manaroute.route.RouteCatalogDtos.CreateRoute;
import com.manaroute.route.RouteCatalogDtos.CreateVersion;
import com.manaroute.route.RouteCatalogDtos.RetireRoute;
import com.manaroute.route.RouteCatalogDtos.RouteResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RouteCatalogController {

    public static final String ROUTES = "/api/v1/routes";
    public static final String ROUTE = ROUTES + "/{id}";
    public static final String ADMIN_ROUTES = "/api/v1/admin/routes";
    public static final String VERSIONS = ADMIN_ROUTES + "/{id}/versions";
    public static final String RETIRE = ADMIN_ROUTES + "/{id}/retire";

    private final RouteCatalogService routes;

    RouteCatalogController(RouteCatalogService routes) {
        this.routes = routes;
    }

    @GetMapping(ROUTES)
    ResponseEntity<AdminPage<RouteResponse>> list(@AuthenticationPrincipal Principal actor,
                                                  @RequestParam MultiValueMap<String, String> query) {
        boolean includeInactive = CatalogRequest.includeInactive(query, actor);
        var page = AdminInput.page(query, Set.of("includeInactive", "originId", "destinationId"));
        Long origin = query.containsKey("originId") ? AdminInput.id(query.getFirst("originId")) : null;
        Long destination = query.containsKey("destinationId") ? AdminInput.id(query.getFirst("destinationId")) : null;
        if ((origin == null) != (destination == null) || (origin != null && origin.equals(destination))) {
            throw ApiFailure.validation();
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(routes.list(includeInactive, origin, destination, page));
    }

    @GetMapping(ROUTE)
    ResponseEntity<RouteResponse> get(@AuthenticationPrincipal Principal actor, @PathVariable String id,
                                      @RequestParam MultiValueMap<String, String> query) {
        CatalogRequest.noQuery(query);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(routes.get(AdminInput.id(id), CatalogRequest.isAdministrator(actor)));
    }

    @PostMapping(ADMIN_ROUTES)
    ResponseEntity<RouteResponse> create(@AuthenticationPrincipal Principal actor, @RequestBody CreateRoute request,
                                         @RequestParam MultiValueMap<String, String> query) {
        CatalogRequest.noQuery(query);
        return created(routes.create(actor.userId(), request.routeCode(), request.definition()));
    }

    @PostMapping(VERSIONS)
    ResponseEntity<RouteResponse> createVersion(@AuthenticationPrincipal Principal actor, @PathVariable String id,
                                                @RequestBody CreateVersion request,
                                                @RequestParam MultiValueMap<String, String> query) {
        CatalogRequest.noQuery(query);
        return created(routes.createVersion(actor.userId(), AdminInput.id(id), request.definition()));
    }

    @PostMapping(RETIRE)
    RouteResponse retire(@AuthenticationPrincipal Principal actor, @PathVariable String id,
                         @RequestBody RetireRoute request, @RequestParam MultiValueMap<String, String> query) {
        CatalogRequest.noQuery(query);
        return routes.retire(actor.userId(), AdminInput.id(id), AdminInput.reason(request.reason()));
    }

    private static ResponseEntity<RouteResponse> created(RouteResponse response) {
        return ResponseEntity.created(URI.create(ROUTES + "/" + response.routeId())).body(response);
    }
}
