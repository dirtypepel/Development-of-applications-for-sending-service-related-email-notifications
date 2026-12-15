package ru.course.mailer;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Проверенные данные одной рассылки. */
record Campaign(List<Recipient> recipients, String subject, String body) {
    private static final List<String> HEADERS = List.of("name", "email");

    /** Загружает CSV и текст письма. */
    static Campaign load(Path recipientsFile, Path bodyFile, String subject) throws IOException {
        if (subject.isBlank() || subject.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Укажите тему письма в одну строку.");
        }
        String body = readText(bodyFile).strip();
        if (body.isBlank()) {
            throw new IllegalArgumentException("Файл с текстом письма пуст.");
        }
        return new Campaign(readRecipients(recipientsFile), subject.strip(), body);
    }

    /** Читает UTF-8 и убирает необязательную отметку BOM. */
    private static String readText(Path file) throws IOException {
        String text = Files.readString(file, StandardCharsets.UTF_8);
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }

    /** Проверяет заголовок, данные и уникальность получателей. */
    private static List<Recipient> readRecipients(Path file) throws IOException {
        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get();
        try (CSVParser parser = CSVParser.parse(readText(file), format)) {
            if (!parser.getHeaderNames().equals(HEADERS)) {
                throw new IllegalArgumentException("Первая строка CSV должна быть name,email.");
            }
            List<Recipient> recipients = parser.getRecords().stream().map(Campaign::readRecipient).toList();
            if (recipients.isEmpty()) {
                throw new IllegalArgumentException("В списке CSV нет получателей.");
            }
            Set<String> addresses = new HashSet<>();
            if (!recipients.stream().map(Recipient::addressKey).allMatch(addresses::add)) {
                throw new IllegalArgumentException("В списке повторяется почтовый адрес.");
            }
            return recipients;
        } catch (UncheckedIOException exception) {
            // getRecords() оборачивает ошибку чтения CSV в UncheckedIOException.
            throw exception.getCause();
        }
    }

    /** Проверяет одну запись CSV. */
    private static Recipient readRecipient(CSVRecord record) {
        try {
            if (!record.isConsistent()) {
                throw new IllegalArgumentException("Ожидаются два поля: имя и email.");
            }
            return new Recipient(record.get("name"), record.get("email"));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Запись CSV " + record.getRecordNumber()
                    + ": " + exception.getMessage(), exception);
        }
    }

    /** Собирает персональное приветствие и основной текст письма. */
    String messageFor(Recipient recipient) {
        return "Добрый день, " + recipient.name() + "!\n\n" + body;
    }
}
