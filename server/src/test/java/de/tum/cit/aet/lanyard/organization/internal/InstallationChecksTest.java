package de.tum.cit.aet.lanyard.organization.internal;

import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.InstallationProblem.MISSING_PERMISSIONS;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.InstallationProblem.NOT_ALL_REPOSITORIES;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.InstallationProblem.NOT_INSTALLED;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.InstallationProblem.SUSPENDED;
import static de.tum.cit.aet.lanyard.organization.OrganizationCatalog.InstallationProblem.WRONG_ACCOUNT;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

import de.tum.cit.aet.lanyard.provisioning.ProvisioningCommands.Installation;

class InstallationChecksTest {

    private static final Map<String, String> EXPECTED = Map.of("members", "write", "administration", "write",
            "metadata", "read");

    @Test
    void verifiesEveryPartOfTheInstallation() {
        assertThat(InstallationChecks.check(7, null)).isEqualTo(NOT_INSTALLED);
        assertThat(InstallationChecks.check(1, new Installation(5, 7, "Organization", "all", false, EXPECTED)))
                .isEqualTo(WRONG_ACCOUNT);
        assertThat(InstallationChecks.check(7, new Installation(5, 7, "User", "all", false, EXPECTED)))
                .isEqualTo(WRONG_ACCOUNT);
        assertThat(InstallationChecks.check(7, new Installation(5, 7, "Organization", "all", true, EXPECTED)))
                .isEqualTo(SUSPENDED);
        assertThat(InstallationChecks.check(7, new Installation(5, 7, "Organization", "selected", false, EXPECTED)))
                .isEqualTo(NOT_ALL_REPOSITORIES);
        assertThat(InstallationChecks.check(7, new Installation(5, 7, "Organization", "all", false, Map.of())))
                .isEqualTo(MISSING_PERMISSIONS);
        assertThat(InstallationChecks.check(7, new Installation(5, 7, "Organization", "all", false, EXPECTED)))
                .isNull();
        assertThat(CatalogService.slug("  Équipe   Beispiel! ")).isEqualTo("equipe-beispiel");
    }
}
