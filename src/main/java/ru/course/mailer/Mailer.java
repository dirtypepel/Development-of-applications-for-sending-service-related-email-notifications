package ru.course.mailer;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.net.ssl.SSLException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;

/** Отправляет отдельное MIME-сообщение каждому получателю. */
final class Mailer {
    private static final Logger LOG = LogManager.getLogger(Mailer.class);
    record Result(int accepted, List<Integer> unconfirmed) {
        /** Возвращает итог для пользователя. */
        String summary() {
            return "Принято SMTP: " + accepted + ". Без подтверждения: " + unconfirmed.size()
                + (unconfirmed.isEmpty() ? "." : ". Номера получателей: " + unconfirmed + ".");
        }
    }

    /** Отправляет рассылку через SMTP. */
    Result send(Campaign campaign, SmtpSettings settings, String login, String password) throws MessagingException {
        if (login.isBlank() || password.isEmpty()) {
            throw new IllegalArgumentException("Введите логин и пароль приложения.");
        }
        Session session = Session.getInstance(settings.mailProperties());
        List<Integer> unconfirmed = new ArrayList<>();
        int total = campaign.recipients().size();
        LOG.info("Начало отправки. Получателей: {}.", total);
        Transport transport = session.getTransport("smtp");
        try {
            transport.connect(settings.host(), settings.port(), login, password);
            sendAll(campaign, settings, session, transport, unconfirmed);
        } catch (AuthenticationFailedException exception) {
            throw new MessagingException("SMTP-сервер отклонил вход. Проверьте адрес и пароль приложения.", exception);
        } catch (MessagingException exception) {
            throw new MessagingException(connectionError(exception), exception);
        } finally {
            closeTransport(transport);
        }
        Result result = new Result(total - unconfirmed.size(), List.copyOf(unconfirmed));
        LOG.info("{}", result.summary());
        return result;
    }

    /** Определяет причину ошибки подключения. */
    private String connectionError(MessagingException exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof SocketTimeoutException) {
                return "SMTP-сервер не ответил вовремя. Проверьте сеть и доступность порта.";
            }
            if (cause instanceof UnknownHostException) {
                return "Не удалось найти SMTP-сервер. Проверьте сеть и имя сервера.";
            }
            if (cause instanceof SSLException) {
                return "Не удалось установить защищённое соединение с SMTP-сервером.";
            }
        }
        return "Не удалось подключиться к SMTP. Проверьте сервер, порт и режим TLS.";
    }

    /** Отправляет письма по порядку и фиксирует неподтверждённые попытки. */
    private void sendAll(Campaign campaign, SmtpSettings settings, Session session,
                         Transport transport, List<Integer> unconfirmed) {
        for (int index = 0; index < campaign.recipients().size(); index++) {
            Recipient recipient = campaign.recipients().get(index);
            try {
                MimeMessage message = createMessage(session, settings.from(), campaign, recipient);
                transport.sendMessage(message, message.getAllRecipients());
                LOG.info("SMTP принял письмо №{}.", index + 1);
            } catch (MessagingException exception) {
                unconfirmed.add(index + 1);
                LOG.warn("Письмо №{} без подтверждения ({}).", index + 1,
                        exception.getClass().getSimpleName());
            }
        }
    }

    /** Закрывает соединение, сохраняя исходный результат отправки. */
    private void closeTransport(Transport transport) {
        try {
            transport.close();
        } catch (MessagingException exception) {
            LOG.warn("SMTP-соединение завершилось с ошибкой.");
        }
    }

    /** Создаёт персональное MIME-письмо. */
    MimeMessage createMessage(Session session, String from, Campaign campaign, Recipient recipient)
            throws MessagingException {
        MimeMessage message = new MimeMessage(session);
        message.setFrom(new InternetAddress(from));
        message.setRecipient(Message.RecipientType.TO, new InternetAddress(recipient.email()));
        message.setSubject(campaign.subject(), "UTF-8");
        message.setText(campaign.messageFor(recipient), "UTF-8");
        message.saveChanges();
        return message;
    }
}
