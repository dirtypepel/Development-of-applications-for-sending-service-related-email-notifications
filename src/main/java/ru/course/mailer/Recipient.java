package ru.course.mailer;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import java.util.Locale;

/** Получатель персонального письма. */
record Recipient(String name, String email) {
    /** Проверяет имя и одиночный почтовый адрес. */
    Recipient {
        name = name.strip();
        email = email.strip();
        if (name.isBlank() || name.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Укажите имя без управляющих символов.");
        }
        validateEmail(email);
    }

    /** Проверяет адрес без имени, списка адресов или группы. */
    static void validateEmail(String email) {
        try {
            InternetAddress parsed = new InternetAddress(email, true);
            parsed.validate();
            if (parsed.isGroup() || !email.equals(parsed.getAddress())) {
                throw new AddressException();
            }
        } catch (AddressException exception) {
            throw new IllegalArgumentException("Некорректный email.", exception);
        }
    }

    /** Возвращает ключ адреса для обнаружения дубликатов. */
    String addressKey() {
        int domainStart = email.lastIndexOf('@') + 1;
        return email.substring(0, domainStart) + email.substring(domainStart).toLowerCase(Locale.ROOT);
    }
}
