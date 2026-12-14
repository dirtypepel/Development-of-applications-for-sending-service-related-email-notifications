package ru.course.mailer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class CredentialStoreTest {
    @TempDir
    Path directory;

    @Test
    void encryptsBothValuesAndRequiresMasterPassword() throws Exception {
        var credentials = new CredentialStore.Credentials("sender@example.test", "testing-placeholder");
        char[] master = "demo-master-password".toCharArray();
        Path path = directory.resolve("test.p12");
        CredentialStore store = new CredentialStore();

        store.save(path, master, credentials);
        assertEquals(credentials, store.load(path, master));
        String raw = new String(Files.readAllBytes(path), StandardCharsets.ISO_8859_1);
        assertFalse(raw.contains(credentials.login()));
        assertFalse(raw.contains(credentials.password()));
        assertThrows(IllegalArgumentException.class, () -> store.load(path, "incorrect-pass".toCharArray()));
        assertThrows(FileAlreadyExistsException.class, () -> store.save(path, master, credentials));
        assertEquals(credentials, store.load(path, master));
    }

    @Test
    void rejectsShortMasterPassword() {
        assertThrows(IllegalArgumentException.class, () -> new CredentialStore().save(
                directory.resolve("test.p12"), "short".toCharArray(),
                new CredentialStore.Credentials("account", "password")));
    }
}
