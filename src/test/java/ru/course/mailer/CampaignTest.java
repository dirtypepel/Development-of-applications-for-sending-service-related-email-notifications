package ru.course.mailer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class CampaignTest {
    @TempDir
    Path directory;
    private Path message;

    @BeforeEach
    void prepareMessage() throws IOException {
        message = Files.writeString(directory.resolve("message.txt"), "\uFEFFТехнические работы в 18:00.\n");
    }

    @Test
    void personalizesEachRecipientAndSupportsQuotedNames() throws IOException {
        Campaign campaign = load("\uFEFFname,email\nАнна,anna@example.test\n\"Иван, отдел ИТ\",ivan@example.test\n");
        assertEquals(2, campaign.recipients().size());
        assertEquals("Добрый день, Анна!\n\nТехнические работы в 18:00.",
                campaign.messageFor(campaign.recipients().getFirst()));
        assertTrue(campaign.messageFor(campaign.recipients().getLast()).startsWith("Добрый день, Иван, отдел ИТ!"));
    }

    @Test
    void rejectsUnclosedQuote() {
        assertThrows(IOException.class, () -> load("name,email\n\"Анна,anna@example.test\n"));
    }

    @Test
    void rejectsAddressWithoutDomain() {
        var error = assertThrows(IllegalArgumentException.class,
                () -> load("name,email\nАнна,anna@example.test\nИван,invalid\n"));
        assertTrue(error.getMessage().contains("Запись CSV 2"));
    }

    @Test
    void rejectsDuplicateAddressWithDifferentlyCasedDomain() {
        assertThrows(IllegalArgumentException.class,
                () -> load("name,email\nАнна,anna@example.test\nАнна,anna@EXAMPLE.TEST\n"));
    }

    @Test
    void rejectsMissingNameAndUnexpectedColumn() {
        assertThrows(IllegalArgumentException.class, () -> load("name,email\n,anna@example.test\n"));
        assertThrows(IllegalArgumentException.class, () -> load("name,email\nАнна,anna@example.test,extra\n"));
    }

    @Test
    void rejectsEmptyListAndWrongHeader() {
        assertThrows(IllegalArgumentException.class, () -> load("name,email\n"));
        assertThrows(IllegalArgumentException.class, () -> load("email,name\nanna@example.test,Анна\n"));
    }

    @Test
    void rejectsEmptyMessage() throws IOException {
        Files.writeString(message, " \n ");
        assertThrows(IllegalArgumentException.class, () -> load("name,email\nАнна,anna@example.test\n"));
    }

    @Test
    void reportsUnreadableFile() {
        assertThrows(IOException.class, () -> Campaign.load(directory.resolve("missing.csv"), message, "Тема"));
    }

    private Campaign load(String csv) throws IOException {
        Path path = Files.writeString(directory.resolve("recipients.csv"), csv);
        return Campaign.load(path, message, "Обслуживание");
    }
}
