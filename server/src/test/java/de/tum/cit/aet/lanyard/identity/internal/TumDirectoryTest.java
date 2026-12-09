package de.tum.cit.aet.lanyard.identity.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.ServerSocket;
import java.time.Duration;

import javax.naming.NamingException;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.unboundid.ldap.listener.InMemoryDirectoryServer;

import de.tum.cit.aet.lanyard.TumDirectoryStub;

/** The LDAP search behind the TUM ID lookup (spec 019). */
class TumDirectoryTest {

    private static InMemoryDirectoryServer server;

    @BeforeAll
    static void start() {
        server = TumDirectoryStub.start();
    }

    @AfterAll
    static void stop() {
        server.shutDown(true);
    }

    private static TumDirectory directory(String url, String password, int limit) {
        return new TumDirectory(
                new DirectoryConfiguration(url, TumDirectoryStub.BASE, TumDirectoryStub.BIND_DN, Duration.ofSeconds(2),
                        limit, new DirectoryConfiguration.Attributes("uid", "imVorname", "sn", "imHauptEMail")),
                password);
    }

    private static TumDirectory directory() {
        return directory(TumDirectoryStub.url(server), TumDirectoryStub.PASSWORD, 10);
    }

    @Test
    void findsByTumIdPrefixWithNameAndEmail() throws NamingException {
        assertThat(directory().search("GE28d")).containsExactly(
                new TumDirectory.Person("ge28dih", "Benjamin Sebastian Schmitz", "benjamin.schmitz@tum.de"));
    }

    @Test
    void everyWordMustMatchANameTumIdOrEmailPrefix() throws NamingException {
        assertThat(directory().search("be sch")).extracting(TumDirectory.Person::tumId)
                .containsExactlyInAnyOrder("ge28dih", "ge47abc");
        assertThat(directory().search("benjamin schmi")).extracting(TumDirectory.Person::tumId)
                .containsExactly("ge28dih");
        assertThat(directory().search("berta.schmidt@")).extracting(TumDirectory.Person::tumId)
                .containsExactly("ge47abc");
        assertThat(directory().search("  ")).isEmpty();
    }

    @Test
    void escapesFilterCharacters() throws NamingException {
        assertThat(directory().search("*")).isEmpty();
        assertThat(directory().search("star*")).extracting(TumDirectory.Person::tumId).containsExactly("ab12cde");
        assertThat(directory().search("(paren")).extracting(TumDirectory.Person::tumId).containsExactly("ab12cde");
        assertThat(directory().search("x)(uid=*")).isEmpty();
    }

    @Test
    void stopsAtTheLimit() throws NamingException {
        assertThat(directory(TumDirectoryStub.url(server), TumDirectoryStub.PASSWORD, 1).search("ge")).hasSize(1);
    }

    @Test
    void aBlankAddressMeansNoDirectory() {
        var config = new DirectoryConfiguration(" ", "", "", Duration.ofSeconds(2), 10,
                new DirectoryConfiguration.Attributes("uid", "imVorname", "sn", "imHauptEMail"));
        assertThat(config.configured()).isFalse();
    }

    @Test
    void failsWithAWrongPasswordOrWithoutAServer() throws Exception {
        assertThatThrownBy(() -> directory(TumDirectoryStub.url(server), "wrong", 10).search("ge"))
                .isInstanceOf(NamingException.class);
        int port;
        try (var socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        assertThatThrownBy(() -> directory("ldap://localhost:" + port, TumDirectoryStub.PASSWORD, 10).search("ge"))
                .isInstanceOf(NamingException.class);
    }
}
