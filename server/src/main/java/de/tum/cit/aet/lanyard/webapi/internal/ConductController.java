package de.tum.cit.aet.lanyard.webapi.internal;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;

import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@Tag(name = "Conduct")
class ConductController {

    private final AccessWorkflow access;

    ConductController(AccessWorkflow access) {
        this.access = access;
    }

    @GetMapping("/api/conduct")
    AccessWorkflow.Conduct getConduct(@Parameter(hidden = true) @RequestAttribute Caller caller) {
        return access.conduct();
    }

    @GetMapping("/api/access-periods")
    Periods getAccessPeriods(@Parameter(hidden = true) @RequestAttribute Caller caller) {
        var periods = access.accessPeriods();
        return new Periods(periods.presets(), periods.maximum(), CountsFrom.JOINING_THE_TEAM);
    }

    enum CountsFrom {
        JOINING_THE_TEAM
    }

    record Periods(List<String> presets, String maxDuration, CountsFrom countsFrom) {
    }
}
