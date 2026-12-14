package ru.course.mailer;

import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Arrays;

/** Защищённое паролем хранилище PKCS#12 для данных входа SMTP. */
final class CredentialStore {
    record Credentials(String login, String password) {
        /** Проверяет наличие обоих значений. */
        Credentials {
            if (login.isBlank() || password.isEmpty()) {
                throw new IllegalArgumentException("Введите логин и пароль приложения.");
            }
        }

        /** Скрывает значения при преобразовании объекта в строку. */
        @Override
        public String toString() {
            return "Данные входа SMTP";
        }
    }

    /** Создаёт зашифрованный файл. Существующий файл сохраняется. */
    void save(Path path, char[] masterPassword, Credentials credentials) throws IOException {
        if (masterPassword.length < 12) {
            throw new IllegalArgumentException("Мастер-пароль должен содержать не менее 12 символов.");
        }
        try {
            KeyStore store = KeyStore.getInstance("PKCS12");
            store.load(null, masterPassword);
            put(store, "login", credentials.login(), masterPassword);
            put(store, "password", credentials.password(), masterPassword);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            store.store(bytes, masterPassword);
            Files.write(path, bytes.toByteArray(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (GeneralSecurityException exception) {
            throw new IllegalArgumentException("Не удалось зашифровать данные входа.", exception);
        }
    }

    /** Восстанавливает логин и пароль после ввода мастер-пароля. */
    Credentials load(Path path, char[] masterPassword) {
        try (var input = Files.newInputStream(path)) {
            KeyStore store = KeyStore.getInstance("PKCS12");
            store.load(input, masterPassword);
            return new Credentials(get(store, "login", masterPassword), get(store, "password", masterPassword));
        } catch (GeneralSecurityException | IOException exception) {
            throw new IllegalArgumentException("Не удалось открыть хранилище. Проверьте файл и мастер-пароль.", exception);
        }
    }

    /** Помещает значение в защищённую запись хранилища. */
    private void put(KeyStore store, String alias, String value, char[] password)
            throws GeneralSecurityException {
        byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
        try {
            store.setKeyEntry(alias, new SecretKeySpec(encoded, "HmacSHA256"), password, null);
        } finally {
            Arrays.fill(encoded, (byte) 0);
        }
    }

    /** Извлекает значение из защищённой записи. */
    private String get(KeyStore store, String alias, char[] password) throws GeneralSecurityException {
        var key = store.getKey(alias, password);
        if (key == null) {
            throw new GeneralSecurityException("Отсутствует запись " + alias);
        }
        byte[] encoded = key.getEncoded();
        try {
            return new String(encoded, StandardCharsets.UTF_8);
        } finally {
            Arrays.fill(encoded, (byte) 0);
        }
    }
}
