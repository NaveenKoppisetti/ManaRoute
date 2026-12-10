package com.manaroute.audit;

import java.math.BigDecimal;
import java.util.List;

import com.manaroute.location.Location;
import com.manaroute.location.LocationType;
import com.manaroute.route.Route;
import com.manaroute.route.RouteStop;
import com.manaroute.route.RouteType;

public final class CatalogAuditSnapshots {

    private CatalogAuditSnapshots() {
    }

    public record LocationState(String locationId, String locationCode, String name, String nameTelugu,
                                String district, LocationType locationType, BigDecimal latitude, BigDecimal longitude,
                                boolean active, boolean demo) {

        public static LocationState from(Location location) {
            return new LocationState(location.getId().toString(), location.getLocationCode(), location.getName(),
                    location.getNameTelugu(), location.getDistrict(), location.getLocationType(), location.getLatitude(),
                    location.getLongitude(), location.isActive(), location.isDemo());
        }
    }

    public record RouteState(String routeId, String routeCode, int version, String routeName, RouteType routeType,
                             BigDecimal estimatedDistanceKm, Integer estimatedDurationMinutes, boolean active,
                             boolean demo, List<StopState> stops) {

        public static RouteState from(Route route, List<RouteStop> stops) {
            return new RouteState(route.getId().toString(), route.getRouteCode(), route.getVersion(),
                    route.getRouteName(), route.getRouteType(), route.getEstimatedDistanceKm(),
                    route.getEstimatedDurationMinutes(), route.isActive(), route.isDemo(),
                    stops.stream().map(StopState::from).toList());
        }
    }

    public record StopState(String routeStopId, String locationId, int sequence, BigDecimal distanceFromOriginKm,
                            int travelOffsetMinutes) {

        private static StopState from(RouteStop stop) {
            return new StopState(stop.getId().toString(), stop.getLocation().getId().toString(),
                    stop.getStopSequence(), stop.getDistanceFromOriginKm(), stop.getTravelOffsetMinutes());
        }
    }
}
