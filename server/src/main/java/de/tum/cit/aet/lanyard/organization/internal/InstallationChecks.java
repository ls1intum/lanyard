package de.tum.cit.aet.lanyard.organization.internal;

import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.InstallationProblem;

import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Installation;

final class InstallationChecks {

    private InstallationChecks() {
    }

    static InstallationProblem check(long orgId, Installation installation) {
        if (installation == null) {
            return InstallationProblem.NOT_INSTALLED;
        }
        if (installation.accountId() != orgId || !"Organization".equals(installation.accountType())) {
            return InstallationProblem.WRONG_ACCOUNT;
        }
        if (installation.suspended()) {
            return InstallationProblem.SUSPENDED;
        }
        if (!"all".equals(installation.repositorySelection())) {
            return InstallationProblem.NOT_ALL_REPOSITORIES;
        }
        var permissions = installation.permissions();
        if (!"write".equals(permissions.get("members")) || !"write".equals(permissions.get("administration"))
                || !("read".equals(permissions.get("metadata")) || "write".equals(permissions.get("metadata")))) {
            return InstallationProblem.MISSING_PERMISSIONS;
        }
        return null;
    }
}
