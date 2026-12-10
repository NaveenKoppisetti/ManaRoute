package com.manaroute.route;

import java.math.BigDecimal;
import java.util.List;

final class RouteCatalogDtos {

    private RouteCatalogDtos() {
    }

    record CreateRoute(String routeCode, String routeName, String routeType, BigDecimal estimatedDistanceKm,
                       Integer estimatedDurationMinutes, List<StopRequest> stops, Boolean demo) {

        RouteDefinition definition() {
            return RouteDefinition.validate(routeName, routeType, estimatedDistanceKm, estimatedDurationMinutes,
                    stops, demo);
        }
    }

    record CreateVersion(String routeName, String routeType, BigDecimal estimatedDistanceKm,
                         Integer estimatedDurationMinutes, List<StopRequest> stops, Boolean demo) {

        RouteDefinition definition() {
            return RouteDefinition.validate(routeName, routeType, estimatedDistanceKm, estimatedDurationMinutes,
                    stops, demo);
        }
    }

    record StopRequest(String locationId, Integer sequence, BigDecimal distanceFromOriginKm,
                       Integer travelOffsetMinutes) {
    }

    record RetireRoute(String reason) {
    }

    record StopResponse(String routeStopId, String locationId, String name, int sequence,
                        BigDecimal distanceFromOriginKm, int travelOffsetMinutes) {

        static StopResponse from(RouteStop stop) {
            var location = stop.getLocation();
            return new StopResponse(stop.getId().toString(), location.getId().toString(), location.getName(),
                    stop.getStopSequence(), stop.getDistanceFromOriginKm(), stop.getTravelOffsetMinutes());
        }
    }

    record RouteResponse(String routeId, String routeCode, int version, String routeName, RouteType routeType,
                         BigDecimal estimatedDistanceKm, Integer estimatedDurationMinutes, boolean active,
                         boolean demo, List<StopResponse> stops) {

        static RouteResponse from(Route route, List<RouteStop> stops) {
            return new RouteResponse(route.getId().toString(), route.getRouteCode(), route.getVersion(),
                    route.getRouteName(), route.getRouteType(), route.getEstimatedDistanceKm(),
                    route.getEstimatedDurationMinutes(), route.isActive(), route.isDemo(),
                    stops.stream().map(StopResponse::from).toList());
        }
    }
}
