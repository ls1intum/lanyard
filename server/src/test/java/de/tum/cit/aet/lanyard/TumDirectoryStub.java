package de.tum.cit.aet.lanyard;

import org.springframework.test.context.DynamicPropertyRegistry;

import com.unboundid.ldap.listener.InMemoryDirectoryServer;
import com.unboundid.ldap.listener.InMemoryDirectoryServerConfig;
import com.unboundid.ldap.listener.InMemoryListenerConfig;
import com.unboundid.ldap.sdk.LDAPException;
import com.unboundid.ldif.LDIFException;

/** An in-memory TUM directory (LDAP) with the attribute names of the TUM identity directory (spec 019). */
public final class TumDirectoryStub {

    public static final String BASE = "ou=users,dc=tum,dc=test";

    public static final String BIND_DN = "cn=lanyard,dc=tum,dc=test";

    public static final String PASSWORD = "directory-test-password";

    /** The integration tests' directory, started once with their context. */
    private static InMemoryDirectoryServer shared;

    private TumDirectoryStub() {
    }

    /** Starts a directory with three people; the caller shuts it down. */
    public static InMemoryDirectoryServer start() {
        try {
            var config = new InMemoryDirectoryServerConfig("dc=tum,dc=test");
            config.setSchema(null);
            config.addAdditionalBindCredentials(BIND_DN, PASSWORD);
            config.setListenerConfigs(InMemoryListenerConfig.createLDAPConfig("ldap", 0));
            var server = new InMemoryDirectoryServer(config);
            server.add("dn: dc=tum,dc=test", "objectClass: domain", "dc: tum");
            server.add("dn: " + BASE, "objectClass: organizationalUnit", "ou: users");
            person(server, "ge28dih", "Benjamin Sebastian", "Schmitz", "benjamin.schmitz@tum.de");
            person(server, "ge47abc", "Berta", "Schmidt", "berta.schmidt@tum.de");
            person(server, "ab12cde", "Star*", "(Parens)", "star@tum.de");
            server.startListening();
            return server;
        }
        catch (LDAPException | LDIFException error) {
            throw new IllegalStateException(error);
        }
    }

    private static void person(InMemoryDirectoryServer server, String uid, String first, String last, String mail)
            throws LDAPException, LDIFException {
        server.add("dn: uid=" + uid + "," + BASE, "objectClass: inetOrgPerson", "uid: " + uid, "imVorname: " + first,
                "sn: " + last, "cn: " + first + " " + last, "imHauptEMail: " + mail);
    }

    public static String url(InMemoryDirectoryServer server) {
        return "ldap://localhost:" + server.getListenPort();
    }

    static synchronized void properties(DynamicPropertyRegistry values) {
        if (shared == null) {
            shared = start();
        }
        values.add("lanyard.ldap.url", () -> url(shared));
        values.add("lanyard.ldap.base", () -> BASE);
        values.add("lanyard.ldap.bind-dn", () -> BIND_DN);
        values.add("ldap-password", () -> PASSWORD);
    }
}
