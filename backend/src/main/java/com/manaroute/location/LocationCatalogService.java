package com.manaroute.location;

import java.math.BigDecimal;
import java.util.List;

import com.manaroute.admin.AdminInput;
import com.manaroute.admin.AdminPage;
import com.manaroute.audit.AuditWriter;
import com.manaroute.audit.CatalogAuditSnapshots.LocationState;
import com.manaroute.common.api.ApiFailure;
import com.manaroute.common.api.CatalogRequest;
import com.manaroute.common.persistence.CatalogValues;
import com.manaroute.common.persistence.PostgresLockTimeout;
import com.manaroute.location.LocationCatalogDtos.LocationResponse;
import com.manaroute.location.LocationCatalogDtos.UpdateLocation;
import com.manaroute.route.RouteStopRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class LocationCatalogService {

    private final LocationRepository locations;
    private final RouteStopRepository stops;
    private final AuditWriter audit;
    private final PostgresLockTimeout lockTimeout;

    LocationCatalogService(LocationRepository locations, RouteStopRepository stops, AuditWriter audit,
                           PostgresLockTimeout lockTimeout) {
        this.locations = locations;
        this.stops = stops;
        this.audit = audit;
        this.lockTimeout = lockTimeout;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    AdminPage<LocationResponse> list(boolean includeInactive, String search, Pageable page) {
        var results = search == null ? locations.list(includeInactive, page)
                : locations.search(includeInactive, search, page);
        return AdminPage.from(results, LocationResponse::from);
    }

    @Transactional(readOnly = true)
    LocationResponse get(long id, boolean administrator) {
        return locations.findById(id).filter(location -> administrator || location.isActive())
                .map(LocationResponse::from).orElseThrow(ApiFailure::notFound);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    LocationResponse create(long actorId, Location location) {
        lockTimeout.applyToCurrentTransaction();
        var created = locations.save(location);
        audit.locationCreated(actorId, LocationState.from(created));
        return LocationResponse.from(created);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    LocationResponse update(long actorId, long id, UpdateLocation patch) {
        lockTimeout.applyToCurrentTransaction();
        var location = locations.findAllByIdForUpdate(List.of(id)).stream().findFirst()
                .orElseThrow(ApiFailure::notFound);
        var before = LocationState.from(location);
        var requestedLatitude = patch.hasCoordinates() ? CatalogRequest.validate(() ->
                CatalogValues.coordinate(patch.latitude, BigDecimal.valueOf(90), "latitude")) : before.latitude();
        var requestedLongitude = patch.hasCoordinates() ? CatalogRequest.validate(() ->
                CatalogValues.coordinate(patch.longitude, BigDecimal.valueOf(180), "longitude")) : before.longitude();
        boolean moved = differs(before.latitude(), requestedLatitude) || differs(before.longitude(), requestedLongitude);
        if (moved && stops.existsByLocation_Id(id)) {
            throw new ApiFailure(HttpStatus.CONFLICT, "LOCATION_GEOMETRY_CONFLICT");
        }
        boolean active = patch.active == null ? before.active() : patch.active;
        String reason = active != before.active() ? AdminInput.reason(patch.reason) : null;
        var type = patch.locationType == null ? before.locationType()
                : AdminInput.enumValue(LocationType.class, patch.locationType);
        CatalogRequest.validate(() -> {
            location.update(patch.name == null ? before.name() : patch.name,
                    patch.hasNameTelugu ? patch.nameTelugu : before.nameTelugu(),
                    patch.district == null ? before.district() : patch.district, type,
                    moved ? requestedLatitude : before.latitude(), moved ? requestedLongitude : before.longitude(),
                    active);
            return location;
        });
        var after = LocationState.from(location);
        if (!after.equals(before)) {
            locations.flush();
            audit.locationUpdated(actorId, before, after, reason);
        }
        return LocationResponse.from(location);
    }

    private static boolean differs(BigDecimal first, BigDecimal second) {
        return first == null ? second != null : second == null || first.compareTo(second) != 0;
    }
}
