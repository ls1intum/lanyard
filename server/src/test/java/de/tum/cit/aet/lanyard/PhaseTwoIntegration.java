package de.tum.cit.aet.lanyard;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;

/** An org with one project, an owner, an active maintainer and two students who are already org members. */
abstract class PhaseTwoIntegration extends ServerIntegration {

    Person admin;

    Person owner;

    Person maintainer;

    Person student;

    Person other;

    UUID org;

    UUID project;

    @BeforeEach
    void orgWithProjectAndMaintainer() throws Exception {
        admin = person("admin", 0, true, false);
        owner = person("owner", 5, false, true);
        maintainer = person("maintainer", 7, false, true);
        student = person("student", 8, false, true);
        other = person("other", 9, false, true);
        UPSTREAM.owners.add("github-5");
        UPSTREAM.activeUsers.addAll(List.of("github-7", "github-8", "github-9"));
        org = linkAndVerify(admin);
        project = project(org, "Alpha", admin);
        processWork();
        access.appoint(project, maintainer.tumId(), LocalDate.parse("2027-06-30"), admin.caller());
        processWork();
        conduct();
    }

    UUID request(Person who, UUID target) throws Exception {
        return uuid(response(signed(
                body(post("/api/projects/{id}/requests", target), Map.of("conductSha256", HASH, "duration", "P4M")),
                who), 201), "id");
    }

    /** Requests and approves; the person is in the org already, so the membership becomes active at once. */
    UUID member(Person who) throws Exception {
        UUID request = request(who, project);
        response(
                signed(body(post("/api/requests/{id}/approve", request), Map.of("pictureConfirmed", true)), maintainer),
                200);
        processWork();
        return sql.sql("SELECT id FROM membership WHERE user_id = ? AND status = 'ACTIVE'").param(who.id())
                .query(UUID.class).single();
    }

    long count(String query, Object... params) {
        var statement = sql.sql(query);
        for (Object param : params) {
            statement = statement.param(param);
        }
        return statement.query(Long.class).single();
    }

    long mails(String email, String subjectPart) {
        return count("SELECT count(*) FROM mail_outbox WHERE recipient_email = ? AND subject LIKE ?", email,
                "%" + subjectPart + "%");
    }
}
