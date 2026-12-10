package com.manaroute.route;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

public interface RouteRepository extends Repository<Route, Long> {

    Route save(Route route);

    Optional<Route> findById(Long id);

    Optional<Route> findByRouteCodeAndVersion(String canonicalCode, int version);

    Optional<Route> findFirstByRouteCodeOrderByVersionDesc(String canonicalCode);

    Optional<Route> findByRouteCodeAndActiveTrue(String canonicalCode);

    @Query("select route.routeCode from Route route where route.id = :id")
    Optional<String> findFamilyCode(Long id);

    @Query("""
            select route from Route route
            where (:includeInactive = true or route.active = true)
              and (:origin is null or exists (
                  select pickup.id from RouteStop pickup, RouteStop dropoff
                  where pickup.route = route and dropoff.route = route
                    and pickup.location.id = :origin and dropoff.location.id = :destination
                    and pickup.stopSequence < dropoff.stopSequence
              ))
            """)
    Page<Route> search(boolean includeInactive, Long origin, Long destination, Pageable page);

    void flush();

    /** Locks version 1 even after retirement. Acquire any required location locks first. */
    @Transactional(propagation = Propagation.MANDATORY)
    @Query(value = "SELECT * FROM routes WHERE route_code = :code AND version = 1 FOR UPDATE", nativeQuery = true)
    Optional<Route> findFamilyAnchorForUpdate(@Param("code") String code);
}
