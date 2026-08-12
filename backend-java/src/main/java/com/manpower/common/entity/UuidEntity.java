package com.manpower.common.entity;

import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;
import java.io.Serializable;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * Base entity for app-assigned (not DB-generated) UUID primary keys.
 *
 * Implements {@link Persistable} so Spring Data JPA calls {@code entityManager.persist()}
 * on the first save instead of {@code merge()} -- without this, a pre-populated
 * non-null {@code id} field makes Spring Data think the row already exists and issue an
 * extra SELECT before every insert. That extra round trip matters on the punch-record
 * write path (see attendance.PunchService), which is why this exists as a deliberate
 * base class rather than a plain {@code @Id private UUID id}.
 */
@MappedSuperclass
public abstract class UuidEntity implements Persistable<UUID>, Serializable {

    @Id
    private UUID id = UUID.randomUUID();

    @Transient
    private boolean isNew = true;

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostPersist
    @PostLoad
    void markNotNew() {
        isNew = false;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof UuidEntity other)) {
            return false;
        }
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
