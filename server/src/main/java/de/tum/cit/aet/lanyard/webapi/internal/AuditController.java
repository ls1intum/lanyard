package de.tum.cit.aet.lanyard.webapi.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonInclude;

import tools.jackson.databind.json.JsonMapper;

import de.tum.cit.aet.lanyard.access.PermissionCheck;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.organization.OrganizationCatalog;
import de.tum.cit.aet.lanyard.platform.AuditLog;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * The audit log (spec 015, OVW-5): maintainers read the events of their projects, org admins those of their orgs,
 * platform admins all; the scope comes from the caller's roles on every call (DD-41).
 */
@RestController
@Tag(name = "Audit")
class AuditController {

    static final int MAX_EXPORT = 10_000;

    private final AuditLog audit;

    private final PermissionCheck permissions;

    private final UserDirectory users;

    private final OrganizationCatalog catalog;

    private final JsonMapper json;

    AuditController(AuditLog audit, PermissionCheck permissions, UserDirectory users, OrganizationCatalog catalog,
            JsonMapper json) {
        this.audit = audit;
        this.permissions = permissions;
        this.users = users;
        this.catalog = catalog;
        this.json = json;
    }

    @GetMapping("/api/audit-events")
    @ApiResponse(responseCode = "200", description = "A page of events. With format=json, a download of the matching events as a JSON array of AuditEntryView; with format=csv, a CSV download. Exports are fetched by link, not by the generated client.", content = {
            @Content(mediaType = "application/json", schema = @Schema(implementation = AuditPage.class)),
            @Content(mediaType = "text/csv", schema = @Schema(type = "string")) })
    ResponseEntity<?> listAuditEvents(@RequestParam(required = false) String q,
            @RequestParam(required = false) UUID actor, @RequestParam(required = false) UUID affectedUser,
            @RequestParam(required = false) UUID organization, @RequestParam(required = false) UUID project,
            @RequestParam(required = false) String action, @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @Parameter(schema = @Schema(allowableValues = { "newest",
                    "oldest" })) @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            @Parameter(schema = @Schema(allowableValues = { "csv",
                    "json" })) @RequestParam(required = false) String format,
            @AuthenticationPrincipal Caller caller) {
        var scope = permissions.auditScope(caller);
        if (!sort.equals("newest") && !sort.equals("oldest")) {
            throw DomainProblem.invalid("invalid_sort");
        }
        boolean export = format != null;
        if (!export && (page < 0 || size < 1 || size > 100)) {
            throw DomainProblem.invalid("invalid_page");
        }
        if (export && !format.equals("csv") && !format.equals("json")) {
            throw DomainProblem.invalid("invalid_format");
        }
        var query = new AuditLog.Query(scope.all(), scope.organizations(), scope.projects(), q, actor, affectedUser,
                organization, project, action, from, to, "oldest".equals(sort), export ? 0 : page,
                export ? MAX_EXPORT : size);
        var result = audit.search(query);
        var items = views(result.items());
        if (!export) {
            return ResponseEntity.ok(new AuditPage(items, result.total(), page, size));
        }
        if (format.equals("json")) {
            return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"lanyard-audit.json\"")
                    .body(json.writeValueAsString(items));
        }
        return ResponseEntity.ok().contentType(new MediaType("text", "csv"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"lanyard-audit.csv\"").body(csv(items));
    }

    private List<AuditEntryView> views(List<AuditLog.Entry> entries) {
        var ids = entries.stream().flatMap(entry -> Stream.of(entry.actor(), entry.affectedUser()))
                .filter(Objects::nonNull).distinct().toList();
        var people = users.accounts(ids).stream()
                .collect(Collectors.toMap(UserDirectory.Account::id, Function.identity()));
        var orgs = new HashMap<UUID, String>();
        var projects = new HashMap<UUID, String>();
        return entries.stream().map(entry -> {
            var actor = entry.actor() == null ? null : people.get(entry.actor());
            var affected = entry.affectedUser() == null ? null : people.get(entry.affectedUser());
            return new AuditEntryView(entry.id(), entry.occurredAt(), entry.actorType(), entry.actor(),
                    actor == null ? null : actor.name(), actor == null ? null : actor.tumId(), entry.affectedUser(),
                    affected == null ? null : affected.name(), affected == null ? null : affected.tumId(),
                    entry.action(), entry.organization(), name(orgs, entry.organization(), true), entry.project(),
                    name(projects, entry.project(), false), entry.subject(), entry.oldValue(), entry.newValue(),
                    entry.details());
        }).toList();
    }

    /** The current name of an org or project; null once it is gone. */
    private String name(Map<UUID, String> cache, UUID id, boolean organization) {
        if (id == null) {
            return null;
        }
        return cache.computeIfAbsent(id, key -> {
            try {
                return organization ? catalog.organization(key, false).login() : catalog.project(key).name();
            }
            catch (DomainProblem gone) {
                return null;
            }
        });
    }

    private static String csv(List<AuditEntryView> items) {
        var lines = new ArrayList<String>();
        lines.add("occurredAt,actorType,actor,actorTumId,affectedUser,affectedUserTumId,action,organization,project,"
                + "subject,oldValue,newValue,details");
        for (var item : items) {
            lines.add(Stream
                    .of(item.occurredAt().toString(), item.actorType(), item.actorName(), item.actorTumId(),
                            item.affectedUserName(), item.affectedUserTumId(), item.action(), item.organizationLogin(),
                            item.projectName(), item.subject(), item.oldValue(), item.newValue(), item.details())
                    .map(AuditController::cell).collect(Collectors.joining(",")));
        }
        return String.join("\r\n", lines) + "\r\n";
    }

    /** Quotes a CSV cell and defuses spreadsheet formulas. */
    static String cell(String value) {
        if (value == null) {
            return "";
        }
        String text = value;
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record AuditEntryView(long id, Instant occurredAt, String actorType, UUID actorId, String actorName,
            String actorTumId, UUID affectedUserId, String affectedUserName, String affectedUserTumId, String action,
            UUID organizationId, String organizationLogin, UUID projectId, String projectName, String subject,
            String oldValue, String newValue, String details) {
    }

    record AuditPage(List<AuditEntryView> items, long total, int page, int size) {
    }
}
