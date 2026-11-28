package de.tum.cit.aet.lanyard.identity.internal;

import de.tum.cit.aet.lanyard.identity.Authentication;
import de.tum.cit.aet.lanyard.identity.internal.github.GitHubOAuth;
import de.tum.cit.aet.lanyard.platform.DomainProblem;
import java.net.URI;
import org.springframework.stereotype.Service;

@Service
class IdentityService
        implements Authentication {
    private final FlowCookie cookies;
    private final Accounts accounts;
    private final Keycloak keycloak;
    private final GitHubOAuth github;

    IdentityService(FlowCookie cookies, Accounts accounts, Keycloak keycloak, GitHubOAuth github) {
        this.cookies = cookies;
        this.accounts = accounts;
        this.keycloak = keycloak;
        this.github = github;
    }

    @Override
    public Redirect startSignIn(String returnTo) {
        var flow = cookies.create("login", keycloak.randomNonce(), returnTo);
        return new Redirect(keycloak.authorize(flow), cookies.encode(flow));
    }

    @Override
    public SignIn finishSignIn(String cookie, String code, String state) {
        var flow = cookies.decode(cookie, "login", state);
        if (flow == null || code == null) {
            throw DomainProblem.invalid("state_mismatch");
        }
        Keycloak.Tokens tokens;
        try {
            tokens = keycloak.exchange(code, flow);
        } catch (RuntimeException error) {
            throw DomainProblem.invalid("keycloak_error");
        }
        String tumId = keycloak.tumId(tokens.access());
        if (!tumId.equals(keycloak.tumId(tokens.identity()))) {
            throw DomainProblem.invalid("keycloak_error");
        }
        var account = accounts.signIn(tumId, keycloak.name(tokens.identity()),
                keycloak.email(tokens.identity()), keycloak.admin(tokens.access()));
        String returnTo = flow.returnTo();
        if (returnTo == null) {
            returnTo = account.github() == null || account.pictureConfirmedAt() == null ? "/setup" : "/projects";
        }
        return new SignIn(tokens.session(), returnTo);
    }

    @Override
    public Session refresh(String refreshToken) {
        try {
            if (refreshToken != null) {
                var tokens = keycloak.refresh(refreshToken);
                if (accounts.byTumId(keycloak.tumId(tokens.access())).isPresent()) {
                    return tokens.session();
                }
            }
        } catch (RuntimeException ignored) {
            // The browser receives the same response for every unusable refresh token.
        }
        throw new DomainProblem(401, "session_expired");
    }

    @Override
    public Caller authenticate(String accessToken) {
        var access = keycloak.accessToken(accessToken);
        var account = accounts.byTumId(keycloak.tumId(access))
                .orElseThrow(() -> new DomainProblem(401, "not_signed_in"));
        return new Caller(account.id(), keycloak.admin(access));
    }

    @Override
    public URI endSessionUrl() {
        return keycloak.logout();
    }

    @Override
    public Redirect startGitHubLink(Caller caller) {
        if (accounts.get(caller.userId()).github() != null) {
            throw DomainProblem.conflict("github_already_linked");
        }
        var flow = cookies.create("github", caller.userId().toString(), null);
        return new Redirect(github.authorize(flow.state(), FlowCookie.challenge(flow.verifier())), cookies.encode(flow));
    }

    @Override
    public String finishGitHubLink(Caller caller, String cookie, String code, String state, String error) {
        var flow = cookies.decode(cookie, "github", state);
        if (caller == null || flow == null || !caller.userId().toString().equals(flow.binding())) {
            return "state_mismatch";
        }
        if ("access_denied".equals(error)) {
            return "cancelled";
        }
        if (code == null || error != null) {
            return "error";
        }
        if (accounts.get(caller.userId()).github() != null) {
            return "already_linked";
        }
        GitHubOAuth.Profile profile;
        try {
            profile = github.verify(code, flow.verifier());
        } catch (RuntimeException exception) {
            return "error";
        }
        return accounts.link(caller.userId(), profile.id(), profile.login());
    }
}
