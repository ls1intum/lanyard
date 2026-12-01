package de.tum.cit.aet.lanyard.enforcement.internal;

import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import de.tum.cit.aet.lanyard.enforcement.ReconciliationTrigger;
import de.tum.cit.aet.lanyard.platform.AuditLog;
import de.tum.cit.aet.lanyard.platform.JobRunner;
import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands;

@Component
@ConditionalOnProperty(name = "lanyard.jobs.enabled", matchIfMissing = true)
class EnforcementJobs implements ReconciliationTrigger {

    private final JobRunner jobs;

    private final ProvisioningCommands provisioning;

    private final AuditLog audit;

    private final FailureReports reports;

    private final AdminAlerts alerts;

    private final Clock clock;

    EnforcementJobs(JobRunner jobs, ProvisioningCommands provisioning, AuditLog audit, FailureReports reports,
            AdminAlerts alerts, Clock clock) {
        this.jobs = jobs;
        this.provisioning = provisioning;
        this.audit = audit;
        this.reports = reports;
        this.alerts = alerts;
        this.clock = clock;
    }

    @Scheduled(cron = "${lanyard.jobs.requeue.cron:0 0 2 * * *}", zone = "Europe/Berlin")
    void dailyRequeue() {
        requeueNow();
    }

    @Override
    public boolean requeueNow() {
        return jobs.run("failed-task-requeue", () -> {
            int count = provisioning.requeueFailed(clock.instant());
            audit.append(new AuditLog.Event(null, null, "TASKS_REQUEUED", null, null, null, null, null,
                    Integer.toString(count)));
        });
    }

    @Scheduled(fixedDelayString = "${lanyard.jobs.failure-report.interval:PT15M}")
    void failureReports() {
        jobs.run("failure-report", reports::send);
    }

    @Scheduled(fixedDelayString = "${lanyard.jobs.alert.interval:PT1M}")
    void adminAlerts() {
        jobs.run("admin-alert-delivery", alerts::deliver);
    }

    @Scheduled(cron = "${lanyard.jobs.conduct-alert.cron:0 0 9 * * *}", zone = "Europe/Berlin")
    void checkConduct() {
        jobs.run("conduct-alert", alerts::conduct);
    }
}
