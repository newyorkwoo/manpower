package com.manpower.accounts.repository;

import com.manpower.accounts.entity.User;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmployeeNo(String employeeNo);

    long countByActiveTrue();
}
