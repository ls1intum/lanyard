package de.tum.cit.aet.lanyard.organization.internal;

import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.CleanupMode;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.EnforcementMode;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Exemption;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.ExemptionChange;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.Expectation;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.KnownTeam;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.MappedRepository;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.NewExemption;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import de.tum.cit.aet.lanyard.platform.AuditLog;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import de.tum.cit.aet.lanyard.platform.Settings;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;

/** The enforcement mode of an org, the check switch of each resource and the legacy exemptions (spec 010). */
@Component
class EnforcementSettings {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

    private static final Duration ENDING_SOON = Duration.ofDays(14);

    private final CatalogQueries catalog;

    private final GitHubOrganizationRepository orgs;

    private final GitHubResourceRepository resources;

    private final LegacyExemptionRepository exemptions;

    private final Settings settings;

    private final AuditLog audit;

    private final Clock clock;

    EnforcementSettings(CatalogQueries catalog, GitHubOrganizationRepository orgs, GitHubResourceRepository resources,
            LegacyExemptionRepository exemptions, Settings settings, AuditLog audit, Clock clock) {
        this.catalog = catalog;
        this.orgs = orgs;
        this.resources = resources;
        this.exemptions = exemptions;
        this.settings = settings;
        this.audit = audit;
        this.clock = clock;
    }

    Expectation expectation(UUID orgId, ProvisioningCommands.Org org) {
        var teams = new ArrayList<KnownTeam>();
        var repositories = new ArrayList<MappedRepository>();
        for (var project : catalog.projects(orgId)) {
            boolean reconcile = resources.findById(project.id()).map(GitHubResource::reconcile).orElse(true);
            catalog.teams(project.id()).forEach(team -> teams.add(new KnownTeam(project.id(), project.name(),
                    team.role(), team.githubTeamId(), team.slug(), reconcile)));
            catalog.repos(project.id())
                    .forEach(repo -> repositories.add(new MappedRepository(project.id(), repo.id(), repo.fullName())));
        }
        return new Expectation(orgId, org, mode(orgId), List.copyOf(teams), List.copyOf(repositories));
    }

    EnforcementMode mode(UUID org) {
        return orgs.findById(org).orElseThrow(DomainProblem::notFound).enforcementMode();
    }

    @Transactional
    void setMode(UUID orgId, EnforcementMode mode, UUID actor) {
        catalog.lockOrg(orgId);
        var org = orgs.findById(orgId).orElseThrow(DomainProblem::notFound);
        var previous = org.enforcementMode();
        if (previous != mode) {
            org.enforcementMode(mode);
            audit.append(new AuditLog.Event(actor, null, "ENFORCEMENT_MODE_CHANGED", orgId, null, null, previous.name(),
                    mode.name(), null));
        }
    }

    CleanupMode cleanupMode(UUID org) {
        return orgs.findById(org).orElseThrow(DomainProblem::notFound).cleanupMode();
    }

    @Transactional
    void setCleanupMode(UUID orgId, CleanupMode mode, UUID actor) {
        catalog.lockOrg(orgId);
        var org = orgs.findById(orgId).orElseThrow(DomainProblem::notFound);
        var previous = org.cleanupMode();
        if (previous != mode) {
            org.cleanupMode(mode);
            audit.append(new AuditLog.Event(actor, null, "CLEANUP_MODE_CHANGED", orgId, null, null, previous.name(),
                    mode.name(), null));
        }
    }

    @Transactional
    boolean setReconcile(UUID project, boolean enabled, UUID actor) {
        catalog.lockProject(project);
        var data = catalog.project(project);
        var resource = resources.findById(project).orElseThrow(DomainProblem::notFound);
        if (resource.reconcile() != enabled) {
            resource.reconcile(enabled);
            audit.append(new AuditLog.Event(actor, null, "RESOURCE_CHECK_CHANGED", data.organizationId(), project,
                    data.name(), Boolean.toString(!enabled), Boolean.toString(enabled), null));
        }
        return enabled;
    }

    List<Exemption> exemptions(UUID org) {
        catalog.org(org);
        return exemptions.findByOrganizationIdOrderByEndsAtAscIdAsc(org).stream().map(this::view).toList();
    }

    Exemption exemption(UUID id) {
        return view(exemptions.findById(id).orElseThrow(DomainProblem::notFound));
    }

    @Transactional
    Exemption add(UUID org, NewExemption body, UUID actor) {
        catalog.lockOrg(org);
        Instant now = clock.instant();
        // An exemption whose last day has passed counts as ended (US5.3), so it does not block a new one.
        exemptions
                .findByOrganizationIdAndSubjectTypeAndGithubIdAndEndedAtIsNull(org, body.subjectType(), body.githubId())
                .filter(expired -> !expired.endsAt().isAfter(now)).ifPresent(expired -> {
                    expired.end(expired.endsAt());
                    exemptions.flush();
                });
        Instant end = end(body.endsOn());
        var exemption = new LegacyExemption(org, body.subjectType(), body.githubId(), body.name().strip(), end,
                body.reason().strip(), actor, clock.instant());
        try {
            exemptions.saveAndFlush(exemption);
        }
        catch (DataIntegrityViolationException duplicate) {
            throw DomainProblem.conflict("exemption_exists");
        }
        append(actor, "EXEMPTION_ADDED", exemption, null, body.endsOn().toString());
        return view(exemption);
    }

    @Transactional
    Exemption change(UUID id, ExemptionChange body, UUID actor) {
        var exemption = open(id);
        catalog.lockOrg(exemption.organizationId());
        String before = lastDay(exemption.endsAt()).toString();
        exemption.change(end(body.endsOn()),
                body.reason() == null || body.reason().isBlank() ? exemption.reason() : body.reason().strip());
        append(actor, "EXEMPTION_CHANGED", exemption, before, body.endsOn().toString());
        return view(exemption);
    }

    @Transactional
    void end(UUID id, UUID actor) {
        var exemption = open(id);
        catalog.lockOrg(exemption.organizationId());
        exemption.end(clock.instant());
        append(actor, "EXEMPTION_ENDED", exemption, lastDay(exemption.endsAt()).toString(), null);
    }

    /** Deletes exemptions a year after they ended or their last day passed (spec 019 FR-005). */
    int purgeExemptions() {
        return exemptions.deleteOverBefore(clock.instant().atZone(ZoneOffset.UTC).minusYears(1).toInstant());
    }

    private LegacyExemption open(UUID id) {
        var exemption = exemptions.findById(id).orElseThrow(DomainProblem::notFound);
        if (exemption.endedAt() != null) {
            throw DomainProblem.conflict("exemption_ended");
        }
        return exemption;
    }

    /** An exemption lasts until the end of the chosen day, at most {@code maxDuration} ahead (OD-1003). */
    private Instant end(LocalDate day) {
        LocalDate today = LocalDate.now(clock.withZone(BERLIN));
        if (!day.isAfter(today) || day.isAfter(today.plus(settings.access().maxDuration()))) {
            throw DomainProblem.invalid("end_date_out_of_range");
        }
        return day.plusDays(1).atStartOfDay(BERLIN).toInstant();
    }

    private static LocalDate lastDay(Instant end) {
        return end.atZone(BERLIN).toLocalDate().minusDays(1);
    }

    private Exemption view(LegacyExemption item) {
        Instant now = clock.instant();
        boolean active = item.endedAt() == null && now.isBefore(item.endsAt());
        return new Exemption(item.getId(), item.organizationId(), item.subjectType(), item.githubId(), item.name(),
                lastDay(item.endsAt()), item.endsAt(), item.reason(), item.createdBy(), item.createdAt(),
                item.endedAt(), active, active && now.plus(ENDING_SOON).isAfter(item.endsAt()));
    }

    private void append(UUID actor, String action, LegacyExemption exemption, String before, String after) {
        audit.append(new AuditLog.Event(actor, null, action, exemption.organizationId(), null,
                exemption.subjectType() + ":" + exemption.githubId() + ":" + exemption.name(), before, after,
                exemption.reason()));
    }
}
