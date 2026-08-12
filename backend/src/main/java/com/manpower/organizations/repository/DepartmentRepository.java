package com.manpower.organizations.repository;

import com.manpower.organizations.entity.Department;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DepartmentRepository extends JpaRepository<Department, UUID> {

    /**
     * All descendant department ids (including the department itself), walking
     * {@code parent_id} down the tree -- same recursive-CTE approach as the Django
     * project's {@code Department.subtree_ids()}, used by employee/location visibility
     * for DEPARTMENT-scoped roles.
     */
    @Query(
            value = """
                    WITH RECURSIVE subtree AS (
                        SELECT id FROM organizations_department WHERE id = :departmentId
                        UNION ALL
                        SELECT d.id FROM organizations_department d
                        INNER JOIN subtree s ON d.parent_id = s.id
                    )
                    SELECT id FROM subtree
                    """,
            nativeQuery = true)
    List<UUID> subtreeIds(@Param("departmentId") UUID departmentId);
}
