package com.manaroute.location;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.manaroute.admin.AdminInput;
import com.manaroute.common.api.ApiFailure;
import com.manaroute.common.api.CatalogRequest;

final class LocationCatalogDtos {

    private LocationCatalogDtos() {
    }

    record CreateLocation(String locationCode, String name, String nameTelugu, String district, String locationType,
                          BigDecimal latitude, BigDecimal longitude, Boolean demo) {

        Location location() {
            var type = AdminInput.enumValue(LocationType.class, locationType);
            boolean fictional = CatalogRequest.required(demo);
            return CatalogRequest.validate(() ->
                    new Location(locationCode, name, nameTelugu, district, type, latitude, longitude, true, fictional));
        }
    }

    static final class UpdateLocation {

        @JsonSetter(nulls = Nulls.FAIL)
        String name;

        @JsonSetter(nulls = Nulls.FAIL)
        String district;

        @JsonSetter(nulls = Nulls.FAIL)
        String locationType;

        @JsonSetter(nulls = Nulls.FAIL)
        Boolean active;

        @JsonSetter(nulls = Nulls.FAIL)
        String reason;

        String nameTelugu;
        boolean hasNameTelugu;
        BigDecimal latitude;
        BigDecimal longitude;
        private boolean hasLatitude;
        private boolean hasLongitude;

        @JsonSetter("nameTelugu")
        void setNameTelugu(String value) {
            nameTelugu = value;
            hasNameTelugu = true;
        }

        @JsonSetter("latitude")
        void setLatitude(BigDecimal value) {
            latitude = value;
            hasLatitude = true;
        }

        @JsonSetter("longitude")
        void setLongitude(BigDecimal value) {
            longitude = value;
            hasLongitude = true;
        }

        boolean hasCoordinates() {
            return hasLatitude && hasLongitude;
        }

        void validate() {
            if (hasLatitude != hasLongitude || (latitude == null) != (longitude == null)
                    || (name == null && district == null && locationType == null && active == null
                    && !hasNameTelugu && !hasCoordinates())) {
                throw ApiFailure.validation();
            }
            if (reason != null) {
                AdminInput.reason(reason);
            }
        }
    }

    record Coordinates(BigDecimal latitude, BigDecimal longitude) {
    }

    record LocationResponse(String locationId, String locationCode, String name, String nameTelugu, String district,
                            LocationType locationType, Coordinates coordinates, boolean active, boolean demo) {

        static LocationResponse from(Location location) {
            var coordinates = location.getLatitude() == null ? null
                    : new Coordinates(location.getLatitude(), location.getLongitude());
            return new LocationResponse(location.getId().toString(), location.getLocationCode(), location.getName(),
                    location.getNameTelugu(), location.getDistrict(), location.getLocationType(), coordinates,
                    location.isActive(), location.isDemo());
        }
    }
}
