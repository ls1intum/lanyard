package de.tum.cit.aet.lanyard.enforcement.internal;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

interface AdminAlertRepository extends JpaRepository<AdminAlert, String> {

    List<AdminAlert> findBySentAtIsNullOrderByKey();

    /** Deletes alerts sent before {@code before}; alerts not sent yet are kept (spec 019 FR-006). */
    @Transactional
    @Modifying
    @Query("DELETE FROM AdminAlert a WHERE a.sentAt < :before")
    int deleteSentBefore(Instant before);
}
