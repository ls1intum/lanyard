package de.tum.cit.aet.lanyard.platform.internal;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Locale;
import java.util.UUID;

import jakarta.persistence.criteria.Predicate;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.tum.cit.aet.lanyard.platform.AuditLog;

@Service
class DatabaseAuditLog implements AuditLog {

    /** The subject that replaces a GitHub person (spec 019 FR-007). */
    static final String ANONYMOUS = "USER (anonymized)";

    private final AuditEventRepository events;

    private final Clock clock;

    DatabaseAuditLog(AuditEventRepository events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    @Override
    public void append(Event event) {
        events.save(new AuditEvent(clock.instant(), event));
    }

    @Override
    @Transactional(readOnly = true)
    public Page search(Query query) {
        var order = query.oldestFirst() ? Sort.by("occurredAt", "id") : Sort.by("occurredAt", "id").descending();
        var page = events.findAll(specification(query), PageRequest.of(query.page(), query.size(), order));
        return new Page(page.getContent().stream().map(AuditEvent::entry).toList(), page.getTotalElements());
    }

    @Override
    @Transactional
    public int erase(UUID user) {
        int deleted = events.deleteAbout(user);
        events.forgetActor(user);
        return deleted;
    }

    @Override
    @Transactional
    public int anonymizeGitHubPeople() {
        var before = clock.instant().atZone(ZoneOffset.UTC).minusYears(1).toInstant();
        return events.anonymizeGitHubPeople(before, ANONYMOUS);
    }

    private static Specification<AuditEvent> specification(Query query) {
        return (root, criteria, builder) -> {
            var conditions = new ArrayList<Predicate>();
            if (!query.all()) {
                var scope = new ArrayList<Predicate>();
                if (!query.organizations().isEmpty()) {
                    scope.add(root.get("organizationId").in(query.organizations()));
                }
                if (!query.projects().isEmpty()) {
                    scope.add(root.get("projectId").in(query.projects()));
                }
                if (scope.isEmpty()) {
                    return builder.disjunction();
                }
                conditions.add(builder.or(scope.toArray(Predicate[]::new)));
            }
            if (query.actor() != null) {
                conditions.add(builder.equal(root.get("actorId"), query.actor()));
            }
            if (query.affectedUser() != null) {
                conditions.add(builder.equal(root.get("affectedUserId"), query.affectedUser()));
            }
            if (query.organization() != null) {
                conditions.add(builder.equal(root.get("organizationId"), query.organization()));
            }
            if (query.project() != null) {
                conditions.add(builder.equal(root.get("projectId"), query.project()));
            }
            if (query.action() != null && !query.action().isBlank()) {
                conditions.add(builder.equal(root.get("action"), query.action().strip()));
            }
            if (query.from() != null) {
                conditions.add(builder.greaterThanOrEqualTo(root.get("occurredAt"), query.from()));
            }
            if (query.to() != null) {
                conditions.add(builder.lessThan(root.get("occurredAt"), query.to()));
            }
            if (query.text() != null && !query.text().isBlank()) {
                String pattern = "%" + query.text().strip().toLowerCase(Locale.ROOT).replace("\\", "\\\\")
                        .replace("%", "\\%").replace("_", "\\_") + "%";
                var text = new ArrayList<Predicate>();
                for (String field : new String[] { "action", "subject", "oldValue", "newValue", "details" }) {
                    text.add(builder.like(builder.lower(root.get(field)), pattern, '\\'));
                }
                conditions.add(builder.or(text.toArray(Predicate[]::new)));
            }
            return builder.and(conditions.toArray(Predicate[]::new));
        };
    }
}
