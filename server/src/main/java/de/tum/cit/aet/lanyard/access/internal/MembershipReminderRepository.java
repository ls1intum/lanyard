package de.tum.cit.aet.lanyard.access.internal;

import org.springframework.data.jpa.repository.JpaRepository;

interface MembershipReminderRepository extends JpaRepository<MembershipReminder, MembershipReminder.Key> {
}
