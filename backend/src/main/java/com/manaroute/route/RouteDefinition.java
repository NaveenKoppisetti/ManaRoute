package com.manaroute.route;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import com.manaroute.admin.AdminInput;
import com.manaroute.common.api.ApiFailure;
import com.manaroute.common.api.CatalogRequest;
import com.manaroute.common.persistence.CatalogValues;
import com.manaroute.route.RouteCatalogDtos.StopRequest;
import org.springframework.http.HttpStatus;

record RouteDefinition(String name, RouteType type, BigDecimal estimatedDistance, Integer estimatedDuration,
                       List<Stop> stops, boolean demo) {

    static RouteDefinition validate(String name, String type, BigDecimal estimatedDistance,
                                    Integer estimatedDuration, List<StopRequest> requestedStops, Boolean demo) {
        if (requestedStops == null || requestedStops.size() < 2 || requestedStops.size() > 50) {
            throw invalidStops();
        }

        var locations = new HashSet<Long>();
        var stops = new ArrayList<Stop>(requestedStops.size());
        int previousOffset = 0;
        BigDecimal lastSuppliedDistance = BigDecimal.ZERO;
        for (int sequence = 0; sequence < requestedStops.size(); sequence++) {
            StopRequest request = requestedStops.get(sequence);
            if (request == null || request.sequence() == null || request.sequence() != sequence
                    || request.travelOffsetMinutes() == null) {
                throw invalidStops();
            }
            long locationId = AdminInput.id(request.locationId());
            int offset = request.travelOffsetMinutes();
            BigDecimal distance = stopDistance(request.distanceFromOriginKm());
            if (!locations.add(locationId) || (sequence == 0 ? offset != 0 : offset <= previousOffset)
                    || (distance != null && (sequence == 0 ? distance.signum() != 0
                    : distance.compareTo(lastSuppliedDistance) < 0))) {
                throw invalidStops();
            }
            stops.add(new Stop(locationId, sequence, distance, offset));
            previousOffset = offset;
            if (distance != null) {
                lastSuppliedDistance = distance;
            }
        }
        BigDecimal distance = CatalogRequest.validate(() -> CatalogValues.distance(estimatedDistance));
        if ((distance != null && (distance.signum() <= 0 || distance.compareTo(lastSuppliedDistance) < 0))
                || (estimatedDuration != null && estimatedDuration < previousOffset)) {
            throw ApiFailure.validation();
        }
        return new RouteDefinition(CatalogRequest.validate(() -> CatalogValues.requiredText(name, "route name")),
                AdminInput.enumValue(RouteType.class, type), distance, estimatedDuration, List.copyOf(stops),
                CatalogRequest.required(demo));
    }

    Route newVersion(String code, int version) {
        return CatalogRequest.validate(() ->
                new Route(code, version, name, type, estimatedDistance, estimatedDuration, true, demo));
    }

    private static BigDecimal stopDistance(BigDecimal distance) {
        try {
            return CatalogValues.distance(distance);
        } catch (IllegalArgumentException invalid) {
            throw invalidStops();
        }
    }

    private static ApiFailure invalidStops() {
        return new ApiFailure(HttpStatus.BAD_REQUEST, "INVALID_STOP_SEQUENCE");
    }

    record Stop(long locationId, int sequence, BigDecimal distance, int offset) {
    }
}
