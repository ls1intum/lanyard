package de.tum.cit.aet.lanyard.webapi.internal;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@Tag(name = "Conduct")
class ConductController {

    private final AccessWorkflow access;

    ConductController(AccessWorkflow access) {
        this.access = access;
    }

    @GetMapping("/api/conduct")
    AccessWorkflow.Conduct getConduct(@AuthenticationPrincipal Caller caller) {
        return access.conduct();
    }

    @GetMapping("/api/access-periods")
    Periods getAccessPeriods(@AuthenticationPrincipal Caller caller) {
        var periods = access.accessPeriods();
        return new Periods(periods.presets(), periods.maximum(), CountsFrom.JOINING_THE_TEAM,
                periods.reminderOffsets());
    }

    enum CountsFrom {
        JOINING_THE_TEAM
    }

    /** {@code reminderOffsets}: how long before a membership ends its holder is reminded (spec 016). */
    record Periods(List<String> presets, String maxDuration, CountsFrom countsFrom, List<String> reminderOffsets) {
    }
}
