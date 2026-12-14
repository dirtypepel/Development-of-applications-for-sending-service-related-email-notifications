package ru.course.mailer;

import java.util.Properties;

/** Параметры SMTP. */
record SmtpSettings(String host, int port, String from, Mode mode) {
    enum Mode {
        STARTTLS, TLS
    }

    /** Проверяет адрес сервера, порт и отправителя. */
    SmtpSettings {
        host = host.strip();
        from = from.strip();
        if (host.isBlank() || host.codePoints().anyMatch(Character::isWhitespace)
                || port < 1 || port > 65535) {
            throw new IllegalArgumentException("Укажите SMTP-сервер и порт от 1 до 65535.");
        }
        Recipient.validateEmail(from);
    }

    /** Настраивает SMTP и тайм-ауты. */
    Properties mailProperties() {
        Properties properties = new Properties();
        properties.setProperty("mail.smtp.connectiontimeout", "8000");
        properties.setProperty("mail.smtp.timeout", "8000");
        properties.setProperty("mail.smtp.writetimeout", "8000");
        properties.setProperty("mail.smtp.quitwait", "false");
        properties.setProperty("mail.smtp.auth", "true");
        properties.setProperty("mail.smtp.ssl.checkserveridentity", "true");
        properties.setProperty("mail.smtp.ssl.enable", String.valueOf(mode == Mode.TLS));
        properties.setProperty("mail.smtp.starttls.enable", String.valueOf(mode == Mode.STARTTLS));
        properties.setProperty("mail.smtp.starttls.required", String.valueOf(mode == Mode.STARTTLS));
        return properties;
    }
}
