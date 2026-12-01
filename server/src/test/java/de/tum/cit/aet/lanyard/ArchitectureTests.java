package de.tum.cit.aet.lanyard;

import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

class ArchitectureTests {

    private static final String ROOT = "de.tum.cit.aet.lanyard";

    private static final Map<String, Set<String>> ALLOWED = Map.of("webapi",
            Set.of("identity", "organization", "access", "platform", "enforcement"), "identity", Set.of("platform"),
            "organization", Set.of("identity", "provisioning", "platform"), "access",
            Set.of("identity", "organization", "provisioning", "platform"), "provisioning", Set.of("platform"),
            "enforcement", Set.of("identity", "organization", "access", "provisioning", "platform"), "platform",
            Set.of());

    private final JavaClasses classes = new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests())
            .importPackages(ROOT);

    @Test
    void moduleDependenciesUsePublicInterfacesAndHaveNoCycles() {
        for (JavaClass source : classes) {
            String origin = module(source);
            if (!ALLOWED.containsKey(origin)) {
                continue;
            }
            for (Dependency dependency : source.getDirectDependenciesFromSelf()) {
                JavaClass target = dependency.getTargetClass();
                String destination = module(target);
                if (ALLOWED.containsKey(destination) && !origin.equals(destination)) {
                    assertThat(ALLOWED.get(origin)).as(dependency.getDescription()).contains(destination);
                    assertThat(target.getPackageName()).as(dependency.getDescription())
                            .isEqualTo(ROOT + "." + destination);
                    assertThat(target.isAnnotatedWith(jakarta.persistence.Entity.class)).as(dependency.getDescription())
                            .isFalse();
                }
            }
        }
        slices().matching(ROOT + ".(*)..").should().beFreeOfCycles().check(classes);
    }

    @Test
    void controllersDelegateRoleChecksAndRepositoriesStayInternal() {
        for (JavaClass source : classes) {
            boolean controller = source.isAnnotatedWith(RestController.class)
                    || source.isAnnotatedWith(Controller.class);
            for (JavaMethodCall call : source.getMethodCallsFromSelf()) {
                String name = call.getTarget().getName();
                if (controller) {
                    assertThat(name).as(call.getDescription()).isNotIn("platformAdmin", "activeMaintainer", "hasRole",
                            "hasAuthority");
                }
            }
            for (Dependency dependency : source.getDirectDependenciesFromSelf()) {
                JavaClass target = dependency.getTargetClass();
                if (target.getPackageName().contains(".internal.github")
                        && !target.getPackageName().contains(".identity.internal.github")) {
                    assertThat(module(source)).as(dependency.getDescription()).isEqualTo("provisioning");
                }
                if (target.getSimpleName().endsWith("Store") && target.getPackageName().startsWith(ROOT)) {
                    assertThat(module(source)).as(dependency.getDescription()).isEqualTo(module(target));
                }
            }
        }
    }

    @Test
    void modulesUseRepositoriesInsteadOfJdbc() {
        for (JavaClass source : classes) {
            for (Dependency dependency : source.getDirectDependenciesFromSelf()) {
                assertThat(dependency.getTargetClass().getPackageName()).as(dependency.getDescription())
                        .doesNotStartWith("org.springframework.jdbc");
            }
        }
    }

    private static String module(JavaClass type) {
        String name = type.getPackageName();
        return name.startsWith(ROOT + ".") ? name.substring(ROOT.length() + 1).split("\\.")[0] : "";
    }
}
