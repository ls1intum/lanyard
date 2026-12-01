package de.tum.cit.aet.lanyard.identity.internal;

import java.net.URI;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

import de.tum.cit.aet.lanyard.identity.Authentication;
import de.tum.cit.aet.lanyard.identity.UserDirectory;
import de.tum.cit.aet.lanyard.identity.internal.github.GitHubOAuth;
import de.tum.cit.aet.lanyard.platform.DomainProblem;

@Service
class IdentityService implements Authentication {

    private static final System.Logger LOG = System.getLogger(IdentityService.class.getName());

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
        }
        catch (RuntimeException error) {
            throw DomainProblem.invalid("keycloak_error");
        }
        String tumId = keycloak.tumId(tokens.access());
        if (!tumId.equals(keycloak.tumId(tokens.identity()))) {
            throw DomainProblem.invalid("keycloak_error");
        }
        UserDirectory.Account account;
        try {
            account = accounts.signIn(tokens.access().getClaimAsString("iss"), tokens.access().getSubject(), tumId,
                    keycloak.name(tokens.identity()), keycloak.email(tokens.identity()),
                    keycloak.admin(tokens.access()));
        }
        catch (DuplicateKeyException error) {
            throw Accounts.identityMismatch();
        }
        String returnTo = flow.returnTo();
        if (returnTo == null) {
            returnTo = account.github() == null || account.pictureConfirmedAt() == null ? "/setup" : "/projects";
        }
        return new SignIn(tokens.session(), returnTo);
    }

    @Override
    public Session refresh(String refreshToken) {
        if (refreshToken == null) {
            throw sessionExpired();
        }
        Keycloak.Tokens tokens;
        try {
            tokens = keycloak.refresh(refreshToken);
        }
        catch (HttpClientErrorException error) {
            // Keycloak rejected the refresh token (invalid_grant): the session has ended.
            throw sessionExpired();
        }
        catch (RestClientException error) {
            // A timeout or a Keycloak server error says nothing about the session. Keep it for the next attempt.
            LOG.log(System.Logger.Level.WARNING, "Keycloak token refresh failed: {0}",
                    error.getClass().getSimpleName());
            throw new DomainProblem(503, "keycloak_unavailable");
        }
        catch (RuntimeException error) {
            // Keycloak answered with tokens that do not validate.
            throw sessionExpired();
        }
        try {
            caller(tokens.access());
        }
        catch (DomainProblem error) {
            throw sessionExpired();
        }
        return tokens.session();
    }

    private static DomainProblem sessionExpired() {
        // The browser receives the same response for every unusable refresh token.
        return new DomainProblem(401, "session_expired");
    }

    @Override
    public Caller authenticate(String accessToken) {
        return caller(keycloak.accessToken(accessToken));
    }

    private Caller caller(Jwt access) {
        var account = accounts.byIdentity(access.getClaimAsString("iss"), access.getSubject(), keycloak.tumId(access))
                .orElseThrow(() -> new DomainProblem(401, "not_signed_in"));
        boolean admin = keycloak.admin(access);
        if (!admin) {
            accounts.clearAdminContact(account.id());
        }
        return new Caller(account.id(), admin);
    }

    @Override
    public URI endSession(String refreshToken) {
        if (refreshToken != null) {
            try {
                keycloak.logout(refreshToken);
                return URI.create("/");
            }
            catch (RestClientException error) {
                LOG.log(System.Logger.Level.WARNING, "Keycloak session revocation failed");
            }
        }
        return keycloak.logout();
    }

    @Override
    public Redirect startGitHubLink(Caller caller) {
        if (accounts.get(caller.userId()).github() != null) {
            throw DomainProblem.conflict("github_already_linked");
        }
        var flow = cookies.create("github", caller.userId().toString(), null);
        return new Redirect(github.authorize(flow.state(), FlowCookie.challenge(flow.verifier())),
                cookies.encode(flow));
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
        }
        catch (RuntimeException exception) {
            return "error";
        }
        return accounts.link(caller.userId(), profile.id(), profile.login());
    }
}
