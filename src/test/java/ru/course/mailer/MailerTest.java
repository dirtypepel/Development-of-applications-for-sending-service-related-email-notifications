package ru.course.mailer;

import jakarta.mail.Session;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class MailerTest {
    @Test
    void buildsUtf8MessageForOneRecipient() throws Exception {
        Recipient anna = new Recipient("Анна", "anna@example.test");
        Recipient ivan = new Recipient("Иван", "ivan@example.test");
        Campaign campaign = new Campaign(List.of(anna, ivan), "Обслуживание", "Проверка.");
        var message = new Mailer().createMessage(Session.getInstance(new Properties()),
                "sender@example.test", campaign, anna);
        assertEquals(1, message.getAllRecipients().length);
        assertEquals("anna@example.test", message.getAllRecipients()[0].toString());
        assertEquals("Обслуживание", message.getSubject());
        assertEquals("Добрый день, Анна!\n\nПроверка.", message.getContent());
    }

    @Test
    void enablesRequiredStartTlsAndCertificateValidation() {
        var settings = new SmtpSettings("smtp.example.test", 587, "sender@example.test", SmtpSettings.Mode.STARTTLS);
        assertEquals("true", settings.mailProperties().getProperty("mail.smtp.starttls.required"));
        assertEquals("true", settings.mailProperties().getProperty("mail.smtp.ssl.checkserveridentity"));
    }

    @Test
    void enablesImplicitTlsAndAuthentication() {
        var settings = new SmtpSettings("smtp.example.test", 465, "sender@example.test", SmtpSettings.Mode.TLS);
        var properties = settings.mailProperties();
        assertEquals("true", properties.getProperty("mail.smtp.ssl.enable"));
        assertEquals("true", properties.getProperty("mail.smtp.auth"));
        assertEquals("false", properties.getProperty("mail.smtp.starttls.enable"));
    }
}
