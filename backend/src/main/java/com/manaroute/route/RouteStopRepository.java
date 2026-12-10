package com.manaroute.route;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface RouteStopRepository extends Repository<RouteStop, Long> {

    RouteStop save(RouteStop routeStop);

    List<RouteStop> findAllByRoute_IdOrderByStopSequence(Long routeId);

    @Query("""
            select stop from RouteStop stop join fetch stop.location
            where stop.route.id in :routeIds
            order by stop.route.id, stop.stopSequence
            """)
    List<RouteStop> findWithLocations(Collection<Long> routeIds);

    boolean existsByLocation_Id(Long locationId);
}
