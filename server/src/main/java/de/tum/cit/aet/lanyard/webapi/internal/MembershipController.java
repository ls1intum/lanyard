package de.tum.cit.aet.lanyard.webapi.internal;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;

import de.tum.cit.aet.lanyard.access.AccessWorkflow;
import de.tum.cit.aet.lanyard.access.AccessWorkflow.OwnMembership;
import de.tum.cit.aet.lanyard.identity.Authentication.Caller;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@Tag(name = "Memberships")
class MembershipController {

    private final AccessWorkflow access;

    MembershipController(AccessWorkflow access) {
        this.access = access;
    }

    @GetMapping("/api/me/memberships")
    List<OwnMembership> listOwnMemberships(@Parameter(hidden = true) @RequestAttribute Caller caller) {
        return access.ownMemberships(caller);
    }
}
