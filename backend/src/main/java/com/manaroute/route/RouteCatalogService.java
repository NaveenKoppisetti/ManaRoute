package com.manaroute.route;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.manaroute.admin.AdminPage;
import com.manaroute.audit.AuditWriter;
import com.manaroute.audit.CatalogAuditSnapshots.RouteState;
import com.manaroute.common.api.ApiFailure;
import com.manaroute.common.persistence.PostgresLockTimeout;
import com.manaroute.location.Location;
import com.manaroute.location.LocationRepository;
import com.manaroute.route.RouteCatalogDtos.RouteResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class RouteCatalogService {

    private final RouteRepository routes;
    private final RouteStopRepository stops;
    private final LocationRepository locations;
    private final AuditWriter audit;
    private final PostgresLockTimeout lockTimeout;

    RouteCatalogService(RouteRepository routes, RouteStopRepository stops, LocationRepository locations,
                        AuditWriter audit, PostgresLockTimeout lockTimeout) {
        this.routes = routes;
        this.stops = stops;
        this.locations = locations;
        this.audit = audit;
        this.lockTimeout = lockTimeout;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    AdminPage<RouteResponse> list(boolean includeInactive, Long origin, Long destination, Pageable page) {
        var versions = routes.search(includeInactive, origin, destination, page);
        if (versions.isEmpty()) {
            return new AdminPage<>(List.of(), versions.getNumber(), versions.getSize(), versions.getTotalElements(),
                    versions.getTotalPages());
        }
        var ids = versions.getContent().stream().map(Route::getId).toList();
        var byRoute = stops.findWithLocations(ids).stream()
                .collect(Collectors.groupingBy(stop -> stop.getRoute().getId()));
        return AdminPage.from(versions, route -> RouteResponse.from(route, byRoute.getOrDefault(route.getId(), List.of())));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    RouteResponse get(long id, boolean administrator) {
        var route = routes.findById(id).filter(version -> administrator || version.isActive())
                .orElseThrow(ApiFailure::notFound);
        return RouteResponse.from(route, stops.findWithLocations(List.of(id)));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    RouteResponse create(long actorId, String code, RouteDefinition definition) {
        var first = definition.newVersion(code, 1);
        lockTimeout.applyToCurrentTransaction();
        var lockedLocations = lockLocations(definition);
        var persisted = routes.save(first);
        var orderedStops = insertStops(persisted, definition, lockedLocations);
        audit.routeCreated(actorId, RouteState.from(persisted, orderedStops));
        return RouteResponse.from(persisted, orderedStops);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    RouteResponse createVersion(long actorId, long id, RouteDefinition definition) {
        lockTimeout.applyToCurrentTransaction();
        String code = routes.findFamilyCode(id).orElseThrow(ApiFailure::notFound);
        var lockedLocations = lockLocations(definition);
        var anchor = routes.findFamilyAnchorForUpdate(code).orElseThrow();
        validateTerminals(anchor, definition);
        var highest = routes.findFirstByRouteCodeOrderByVersionDesc(code).orElseThrow();
        // An exhausted signed INTEGER version must fail before modifying the current active state.
        var next = definition.newVersion(code, Math.incrementExact(highest.getVersion()));
        var previous = routes.findByRouteCodeAndActiveTrue(code);
        RouteState before = null;
        if (previous.isPresent()) {
            var active = previous.get();
            before = RouteState.from(active, stops.findWithLocations(List.of(active.getId())));
            active.retire();
            routes.flush();
        }
        var persisted = routes.save(next);
        var orderedStops = insertStops(persisted, definition, lockedLocations);
        audit.routeVersionCreated(actorId, before, RouteState.from(persisted, orderedStops));
        return RouteResponse.from(persisted, orderedStops);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    RouteResponse retire(long actorId, long id, String reason) {
        lockTimeout.applyToCurrentTransaction();
        String code = routes.findFamilyCode(id).orElseThrow(ApiFailure::notFound);
        routes.findFamilyAnchorForUpdate(code).orElseThrow();
        var route = routes.findById(id).orElseThrow(ApiFailure::notFound);
        if (!route.isActive()) {
            throw new ApiFailure(HttpStatus.CONFLICT, "ACTIVE_ROUTE_CONFLICT");
        }
        var orderedStops = stops.findWithLocations(List.of(id));
        var before = RouteState.from(route, orderedStops);
        route.retire();
        routes.flush();
        audit.routeRetired(actorId, before, RouteState.from(route, orderedStops), reason);
        return RouteResponse.from(route, orderedStops);
    }

    private Map<Long, Location> lockLocations(RouteDefinition definition) {
        var ids = definition.stops().stream().map(RouteDefinition.Stop::locationId).toList();
        var locked = locations.findAllByIdForUpdate(ids);
        if (locked.size() != ids.size()) {
            throw ApiFailure.notFound();
        }
        if (locked.stream().anyMatch(location -> !location.isActive())) {
            throw new ApiFailure(HttpStatus.CONFLICT, "LOCATION_INACTIVE");
        }
        return locked.stream().collect(Collectors.toMap(Location::getId, Function.identity()));
    }

    private void validateTerminals(Route anchor, RouteDefinition definition) {
        var original = stops.findWithLocations(List.of(anchor.getId()));
        if (original.size() < 2) {
            throw new IllegalStateException("The route-family anchor has no complete definition.");
        }
        var successor = definition.stops();
        if (original.getFirst().getLocation().getId() != successor.getFirst().locationId()
                || original.getLast().getLocation().getId() != successor.getLast().locationId()) {
            throw ApiFailure.validation();
        }
    }

    private List<RouteStop> insertStops(Route route, RouteDefinition definition, Map<Long, Location> lockedLocations) {
        return definition.stops().stream()
                .map(stop -> stops.save(new RouteStop(route, lockedLocations.get(stop.locationId()), stop.sequence(),
                        stop.distance(), stop.offset())))
                .toList();
    }
}
