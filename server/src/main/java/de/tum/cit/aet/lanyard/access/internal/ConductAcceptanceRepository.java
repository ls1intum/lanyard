package de.tum.cit.aet.lanyard.access.internal;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.Repository;

/** Acceptances are only added and read. */
interface ConductAcceptanceRepository extends Repository<ConductAcceptance, UUID> {

    ConductAcceptance save(ConductAcceptance acceptance);

    Optional<ConductAcceptance> findById(UUID grantId);
}
