package de.tum.cit.aet.lanyard.enforcement.internal;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

interface AdminAlertRepository extends JpaRepository<AdminAlert, String> {

    List<AdminAlert> findBySentAtIsNullOrderByKey();
}
