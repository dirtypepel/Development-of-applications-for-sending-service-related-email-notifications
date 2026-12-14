package ru.course.mailer;

import javafx.application.Application;
import jakarta.mail.MessagingException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.Console;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.FileAlreadyExistsException;
import java.util.Arrays;
import java.util.Locale;

/** Точка входа для JavaFX и консольного режима. */
public final class Main {
    private static final Logger LOG = LogManager.getLogger(Main.class);

    /** Служебный конструктор точки входа. */
    private Main() {
    }

    /** Запускает выбранный интерфейс приложения. */
    public static void main(String[] args) {
        if (args.length == 0 || (args.length == 1 && args[0].equals("--gui"))) {
            try {
                Application.launch(MailerWindow.class);
            } catch (RuntimeException exception) {
                LOG.error("Не удалось открыть окно. Проверьте доступность графической среды или используйте --help.");
                System.exit(2);
            }
            return;
        }
        int status = runConsole(args);
        if (status != 0) {
            System.exit(status);
        }
    }

    /** Обрабатывает ошибки консольного запуска. */
    static int runConsole(String[] args) {
        try {
            return execute(args);
        } catch (IOException | IllegalArgumentException | MessagingException exception) {
            LOG.error("{}", errorMessage(exception));
            return 2;
        }
    }

    /** Выполняет команду. */
    private static int execute(String[] args) throws IOException, MessagingException {
        if (args.length == 1 && args[0].equals("--help")) {
            System.out.println("""
                    java -jar service-mailer.jar --gui
                    java -jar service-mailer.jar --preview recipients.csv message.txt "Тема"
                    java -jar service-mailer.jar --send recipients.csv message.txt "Тема" host port from TLS|STARTTLS [--credentials файл.p12]
                    java -jar service-mailer.jar --save-credentials файл.p12
                    """);
            return 0;
        }
        if (args.length == 2 && args[0].equals("--save-credentials")) {
            saveCredentials(Path.of(args[1]));
            System.out.println("Зашифрованное хранилище создано.");
            return 0;
        }
        boolean preview = args.length == 4 && args[0].equals("--preview");
        boolean withStore = args.length == 10 && args[8].equals("--credentials");
        boolean send = (args.length == 8 || withStore) && args[0].equals("--send");
        if (!preview && !send) {
            throw new IllegalArgumentException("Проверьте аргументы запуска. Справка: --help.");
        }
        Campaign campaign = Campaign.load(Path.of(args[1]), Path.of(args[2]), args[3]);
        if (preview) {
            System.out.println("Получателей: " + campaign.recipients().size());
            System.out.println("Тема: " + campaign.subject());
            System.out.println(campaign.messageFor(campaign.recipients().getFirst()));
            return 0;
        }
        SmtpSettings settings = parseSettings(args);
        Path store = withStore ? Path.of(args[9]) : null;
        Mailer.Result result = sendFromConsole(campaign, settings, store);
        return result.unconfirmed().isEmpty() ? 0 : 3;
    }

    /** Читает настройки SMTP из аргументов командной строки. */
    private static SmtpSettings parseSettings(String[] args) {
        int port;
        SmtpSettings.Mode mode;
        try {
            port = Integer.parseInt(args[5]);
            mode = SmtpSettings.Mode.valueOf(args[7].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Укажите числовой порт и режим TLS или STARTTLS.", exception);
        }
        return new SmtpSettings(args[4], port, args[6], mode);
    }

    /** Создаёт шифрованный файл по введённым данным и мастер-паролю. */
    private static void saveCredentials(Path path) throws IOException {
        Console console = requireConsole();
        CredentialStore.Credentials credentials = readCredentials(console);
        char[] master = readPassword(console, "Мастер-пароль: ");
        try {
            char[] confirmation = readPassword(console, "Повторите мастер-пароль: ");
            try {
                if (!Arrays.equals(master, confirmation)) {
                    throw new IllegalArgumentException("Мастер-пароли не совпали.");
                }
                new CredentialStore().save(path, master, credentials);
            } finally {
                Arrays.fill(confirmation, '\0');
            }
        } finally {
            Arrays.fill(master, '\0');
        }
    }

    /** Получает данные SMTP для отправки. */
    private static Mailer.Result sendFromConsole(Campaign campaign, SmtpSettings settings, Path store)
            throws MessagingException {
        Mailer mailer = new Mailer();
        Console console = requireConsole();
        CredentialStore.Credentials credentials = store == null ? readCredentials(console) : loadCredentials(console, store);
        return mailer.send(campaign, settings, credentials.login(), credentials.password());
    }

    /** Проверяет доступность интерактивного ввода. */
    private static Console requireConsole() {
        Console console = System.console();
        if (console == null) {
            throw new IllegalArgumentException("Для ввода данных входа откройте интерактивный терминал или JavaFX.");
        }
        return console;
    }

    /** Открывает хранилище и очищает массив с мастер-паролем. */
    private static CredentialStore.Credentials loadCredentials(Console console, Path store) {
        char[] master = readPassword(console, "Мастер-пароль: ");
        try {
            return new CredentialStore().load(store, master);
        } finally {
            Arrays.fill(master, '\0');
        }
    }

    /** Вводит пару SMTP без передачи пароля через аргументы. */
    private static CredentialStore.Credentials readCredentials(Console console) {
        String login = console.readLine("Логин SMTP: ");
        if (login == null) {
            throw new IllegalArgumentException("Ввод данных для входа прерван.");
        }
        char[] password = readPassword(console, "Пароль приложения: ");
        try {
            return new CredentialStore.Credentials(login, new String(password));
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    /** Читает пароль без отображения введённых символов. */
    private static char[] readPassword(Console console, String prompt) {
        char[] password = console.readPassword(prompt);
        if (password == null) {
            throw new IllegalArgumentException("Ввод пароля прерван.");
        }
        return password;
    }

    /** Подбирает сообщение для консоли и JavaFX. */
    static String errorMessage(Throwable error) {
        if (error instanceof FileAlreadyExistsException) {
            return "Файл хранилища уже существует. Укажите другое имя.";
        }
        if (error instanceof IOException) {
            return "Не удалось прочитать входные данные. Проверьте файлы, формат CSV и кодировку UTF-8.";
        }
        if (error instanceof IllegalArgumentException || error instanceof MessagingException) {
            return error.getMessage();
        }
        return "Ошибка выполнения. Проверьте параметры и повторите попытку.";
    }
}
