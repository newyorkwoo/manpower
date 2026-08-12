package com.manpower.locations.repository;

import com.manpower.locations.entity.LocationGroupPermission;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LocationGroupPermissionRepository extends JpaRepository<LocationGroupPermission, UUID> {
}
