package de.tum.cit.aet.lanyard.enforcement.internal;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.transaction.annotation.Transactional;

interface FailureRecipientRepository extends Repository<FailureRecipient, FailureRecipient.Key> {

    List<FailureRecipient> findByIdTaskIdAndIdFailedAt(UUID taskId, Instant failedAt);

    /** Stores the recipient unless already stored: the entity is all key, so a merge is an insert or nothing. */
    FailureRecipient save(FailureRecipient recipient);

    @Transactional
    @Modifying
    @Query(value = "DELETE FROM failure_recipient WHERE failed_at < :before", nativeQuery = true)
    int deleteFailedBefore(Instant before);
}
