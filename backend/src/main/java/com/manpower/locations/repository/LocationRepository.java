package com.manpower.locations.repository;

import com.manpower.locations.entity.Location;
import java.util.Collection;
import java.util.UUID;
import org.locationtech.jts.geom.Point;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LocationRepository extends JpaRepository<Location, UUID> {

    Page<Location> findByLegalEntity_IdIn(Collection<UUID> legalEntityIds, Pageable pageable);

    /** ST_DWithin on the geography column -- radius is meters, native to the geography type (no manual projection needed). */
    @Query(
            value = "SELECT ST_DWithin(point, CAST(:point AS geography), :radiusMeters) "
                    + "FROM locations_location WHERE id = :locationId",
            nativeQuery = true)
    boolean isWithinCircleFence(
            @Param("locationId") UUID locationId, @Param("point") Point point, @Param("radiusMeters") double radiusMeters);

    @Query(
            value = "SELECT ST_Covers(fence_polygon, CAST(:point AS geography)) "
                    + "FROM locations_location WHERE id = :locationId",
            nativeQuery = true)
    boolean isWithinPolygonFence(@Param("locationId") UUID locationId, @Param("point") Point point);
}
