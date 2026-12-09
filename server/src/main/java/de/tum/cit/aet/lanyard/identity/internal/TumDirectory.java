package de.tum.cit.aet.lanyard.identity.internal;

import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import javax.naming.Context;
import javax.naming.NamingException;
import javax.naming.SizeLimitExceededException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import javax.naming.directory.SearchControls;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Read-only search of the TUM directory over LDAP (spec 019), with the JDK's LDAP provider. */
@Component
class TumDirectory {

    /** More words than this only narrow the result further; the rest are ignored. */
    private static final int MAX_WORDS = 4;

    /** The JDK's LDAP provider, named by its class because its module does not export it. */
    private static final String PROVIDER = String.join(".", "com.sun.jndi.ldap", "LdapCtxFactory");

    private final DirectoryConfiguration config;

    private final String password;

    TumDirectory(DirectoryConfiguration config, @Value("${ldap-password:}") String password) {
        this.config = config;
        this.password = password;
    }

    boolean configured() {
        return config.configured();
    }

    record Person(String tumId, String name, String email) {
    }

    /** People whose TUM ID, first or last name or email starts with each word of the text; at most the limit. */
    List<Person> search(String text) throws NamingException {
        var words = Stream.of(text.strip().split("\\s+")).filter(word -> !word.isEmpty()).limit(MAX_WORDS).toList();
        if (words.isEmpty()) {
            return List.of();
        }
        var names = config.attributes();
        String filter = IntStream.range(0, words.size())
                .mapToObj(i -> "(|(%1$s={%5$d}*)(%2$s={%5$d}*)(%3$s={%5$d}*)(%4$s={%5$d}*))".formatted(names.tumId(),
                        names.firstName(), names.lastName(), names.email(), i))
                .collect(Collectors.joining("", "(&(" + names.tumId() + "=*)", ")"));
        var controls = new SearchControls(SearchControls.SUBTREE_SCOPE, config.limit(),
                (int) config.timeout().toMillis(),
                new String[] { names.tumId(), names.firstName(), names.lastName(), names.email() }, false, false);
        DirContext context = new InitialDirContext(environment());
        try {
            var results = context.search(config.base(), filter, words.toArray(), controls);
            var people = new ArrayList<Person>();
            try {
                while (results.hasMore() && people.size() < config.limit()) {
                    var attributes = results.next().getAttributes();
                    String tumId = value(attributes, names.tumId());
                    if (tumId != null) {
                        people.add(new Person(tumId.toLowerCase(Locale.ROOT), name(attributes),
                                value(attributes, names.email())));
                    }
                }
            }
            catch (SizeLimitExceededException ignored) {
                // The directory stops at the limit; the people read so far are the answer.
            }
            finally {
                results.close();
            }
            return people;
        }
        finally {
            context.close();
        }
    }

    private Hashtable<String, Object> environment() {
        var environment = new Hashtable<String, Object>();
        environment.put(Context.INITIAL_CONTEXT_FACTORY, PROVIDER);
        environment.put(Context.PROVIDER_URL, config.url().strip());
        environment.put(Context.REFERRAL, "ignore");
        environment.put("com.sun.jndi.ldap.connect.timeout", String.valueOf(config.timeout().toMillis()));
        environment.put("com.sun.jndi.ldap.read.timeout", String.valueOf(config.timeout().toMillis()));
        if (config.bindDn() == null || config.bindDn().isBlank()) {
            environment.put(Context.SECURITY_AUTHENTICATION, "none");
        }
        else {
            environment.put(Context.SECURITY_AUTHENTICATION, "simple");
            environment.put(Context.SECURITY_PRINCIPAL, config.bindDn());
            environment.put(Context.SECURITY_CREDENTIALS, password);
        }
        return environment;
    }

    private String name(Attributes attributes) throws NamingException {
        String name = Stream
                .of(value(attributes, config.attributes().firstName()),
                        value(attributes, config.attributes().lastName()))
                .filter(part -> part != null && !part.isBlank()).collect(Collectors.joining(" "));
        return name.isEmpty() ? null : name;
    }

    private static String value(Attributes attributes, String name) throws NamingException {
        Attribute attribute = attributes.get(name);
        if (attribute == null || attribute.size() == 0) {
            return null;
        }
        Object value = attribute.get();
        return value == null ? null : value.toString().strip();
    }
}
