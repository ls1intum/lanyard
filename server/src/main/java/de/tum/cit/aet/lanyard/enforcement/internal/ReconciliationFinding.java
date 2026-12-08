package de.tum.cit.aet.lanyard.enforcement.internal;

import static de.tum.cit.aet.lanyard.enforcement.Enforcement.Finding;
import static de.tum.cit.aet.lanyard.enforcement.Enforcement.FindingAction;
import static de.tum.cit.aet.lanyard.enforcement.Enforcement.FindingKind;
import static de.tum.cit.aet.lanyard.enforcement.Enforcement.SubjectType;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "reconciliation_finding")
class ReconciliationFinding {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID runId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FindingKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SubjectType subjectType;

    private Long subjectGithubId;

    private String subjectName;

    private String repository;

    private String found;

    @Column(nullable = false)
    private String plannedAction;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FindingAction action;

    private UUID exemptionId;

    private UUID resourceId;

    private UUID taskId;

    protected ReconciliationFinding() {
    }

    ReconciliationFinding(UUID runId, Comparison.Item item, FindingAction action, UUID taskId) {
        this.id = UUID.randomUUID();
        this.runId = runId;
        this.kind = item.kind();
        this.subjectType = item.subjectType();
        this.subjectGithubId = item.subjectId();
        this.subjectName = item.subjectName();
        this.repository = item.repo() == null ? null : item.repo().fullName();
        this.found = item.found();
        this.plannedAction = item.planned() == null ? "NONE" : item.planned().name();
        this.action = action;
        this.exemptionId = item.exemptionId();
        this.resourceId = item.resourceId();
        this.taskId = taskId;
    }

    UUID id() {
        return id;
    }

    void failed() {
        this.action = FindingAction.FAILED;
    }

    Finding view() {
        return new Finding(id, runId, kind, subjectType, subjectGithubId, subjectName, repository, found, plannedAction,
                action, exemptionId, resourceId, taskId);
    }
}
