package com.manaroute.location;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

public interface LocationRepository extends Repository<Location, Long> {

    Location save(Location location);

    Optional<Location> findById(Long id);

    Optional<Location> findByLocationCode(String canonicalCode);

    @Query("select location from Location location where :includeInactive = true or location.active = true")
    Page<Location> list(boolean includeInactive, Pageable page);

    @Query("""
            select location from Location location
            where (:includeInactive = true or location.active = true)
              and (locate(lower(:search), lower(location.locationCode)) > 0
                  or locate(lower(:search), lower(location.name)) > 0)
            """)
    Page<Location> search(boolean includeInactive, String search, Pageable page);

    void flush();

    /** Locks existing locations in ascending ID order. The caller must check for missing IDs. */
    @Transactional(propagation = Propagation.MANDATORY)
    @Query(value = "SELECT * FROM locations WHERE id IN (:ids) ORDER BY id FOR UPDATE", nativeQuery = true)
    List<Location> findAllByIdForUpdate(@Param("ids") Collection<Long> ids);
}
