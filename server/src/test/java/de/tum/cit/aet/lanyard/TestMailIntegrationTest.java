package de.tum.cit.aet.lanyard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;

import de.tum.cit.aet.lanyard.platform.Notifier;

/** A platform admin sends a test mail to their own address to check the mail relay. */
class TestMailIntegrationTest extends ServerIntegration {

    @Test
    void sendsTheTestMailToTheCallingPlatformAdmin() throws Exception {
        var admin = person("admin", 0, true, false);
        mvc.perform(signed(post("/api/platform/test-mail"), admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.sentTo").value("admin@example.test"));
        var message = ArgumentCaptor.forClass(Notifier.Message.class);
        verify(mail).send(message.capture());
        assertThat(message.getValue().recipients())
                .containsExactly(new Notifier.Recipient("Test admin", "admin@example.test"));
        assertThat(message.getValue().subject()).isEqualTo("Test mail");
        assertThat(
                sql.sql("SELECT count(*) FROM audit_event WHERE action = 'TEST_MAIL_SENT'").query(Long.class).single())
                .isEqualTo(1);
    }

    @Test
    void refusesOthersAndReportsRelayErrors() throws Exception {
        var student = person("student", 8, false, true);
        mvc.perform(signed(post("/api/platform/test-mail"), student)).andExpect(status().isForbidden());
        verify(mail, never()).send(any());
        var admin = person("admin", 0, true, false);
        doThrow(new MailSendException("relay refused")).when(mail).send(any());
        mvc.perform(signed(post("/api/platform/test-mail"), admin)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("mail_unavailable"));
        assertThat(
                sql.sql("SELECT count(*) FROM audit_event WHERE action = 'TEST_MAIL_SENT'").query(Long.class).single())
                .isZero();
    }
}
