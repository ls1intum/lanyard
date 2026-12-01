package de.tum.cit.aet.lanyard.organization.internal;

import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;

import org.springframework.data.domain.Persistable;

/** Entity whose ID the server assigns. It counts as new until stored or loaded, so {@code save} inserts directly. */
@MappedSuperclass
abstract class AssignedIdEntity<I> implements Persistable<I> {

    @Transient
    private boolean stored;

    @Override
    public boolean isNew() {
        return !stored;
    }

    @PostLoad
    @PostPersist
    void markStored() {
        stored = true;
    }
}
