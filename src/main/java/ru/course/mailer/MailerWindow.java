package ru.course.mailer;

import javafx.application.Application;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Окно JavaFX для выбора файлов, проверки и отправки писем. */
public final class MailerWindow extends Application {
    private static final Logger LOG = LogManager.getLogger(MailerWindow.class);

    private final TextField recipients = new TextField();
    private final TextField body = new TextField();
    private final TextField subject = new TextField();
    private final TextField from = new TextField();
    private final PasswordField password = new PasswordField();
    private final TextArea output = new TextArea();
    private final Label status = new Label("Выберите файлы и укажите тему письма.");
    private final VBox form = new VBox(14);
    private final ProgressIndicator progressIndicator = new ProgressIndicator();
    private boolean working;

    /** Создаёт окно приложения. */
    public MailerWindow() {
    }

    /** Собирает форму и показывает окно. */
    @Override
    public void start(Stage stage) {
        Label title = new Label("Сервисная рассылка");
        title.getStyleClass().add("title");
        VBox header = new VBox(title, new Label("Персональные письма по списку получателей"));
        header.getStyleClass().add("header");

        Button preview = new Button("Предпросмотр");
        preview.setOnAction(event -> preview());
        Button send = new Button("Отправить письма");
        send.getStyleClass().add("primary");
        send.setOnAction(event -> send());

        output.setEditable(false);
        output.setFocusTraversable(false);
        output.setWrapText(true);
        output.setPrefRowCount(5);
        output.setPromptText("Здесь появится пример письма или результат отправки.");
        status.setWrapText(true);
        status.getStyleClass().add("status");
        progressIndicator.setPrefSize(20, 20);
        progressIndicator.setMaxSize(20, 20);
        progressIndicator.setVisible(false);
        progressIndicator.managedProperty().bind(progressIndicator.visibleProperty());

        form.getChildren().addAll(filesSection(stage), smtpSection());
        HBox actions = new HBox(10, preview, send, progressIndicator, status);
        actions.setAlignment(Pos.CENTER_LEFT);
        preview.disableProperty().bind(form.disableProperty());
        send.disableProperty().bind(form.disableProperty());
        VBox content = new VBox(14, header, form, actions, output);
        content.setPadding(new Insets(22));
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        Scene scene = new Scene(scroll, 720, 650);
        scene.getStylesheets().add(getClass().getResource("/mailer.css").toExternalForm());
        stage.setScene(scene);
        stage.setTitle("Сервисная рассылка");
        stage.setMinWidth(540);
        stage.setMinHeight(480);
        stage.setOnCloseRequest(event -> {
            if (working) {
                event.consume();
            }
        });
        stage.show();
    }

    /** Добавляет поля для файлов и темы сообщения. */
    private VBox filesSection(Stage stage) {
        GridPane grid = createGrid();
        grid.addRow(0, new Label("Получатели"), fileField(stage, recipients, "*.csv", "Список получателей"));
        grid.addRow(1, new Label("Текст письма"), fileField(stage, body, "*.txt", "Текст письма"));
        subject.setPromptText("Например, Плановое обслуживание");
        grid.addRow(2, new Label("Тема"), subject);
        GridPane.setHgrow(subject, Priority.ALWAYS);
        return section("Письмо", grid);
    }

    /** Добавляет адрес отправителя и пароль приложения Gmail. */
    private VBox smtpSection() {
        GridPane grid = createGrid();
        from.setPromptText("name@gmail.com");
        password.setPromptText("Пароль приложения Google");
        grid.addRow(0, new Label("Адрес Gmail"), from);
        grid.addRow(1, new Label("Пароль приложения"), password);
        GridPane.setHgrow(from, Priority.ALWAYS);
        GridPane.setHgrow(password, Priority.ALWAYS);
        return section("Отправитель Gmail", grid);
    }

    /** Создаёт форму с одинаковыми отступами между полями. */
    private GridPane createGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(8);
        grid.setAlignment(Pos.CENTER_LEFT);
        return grid;
    }

    /** Объединяет подпись и содержимое раздела. */
    private VBox section(String title, GridPane grid) {
        Label label = new Label(title);
        label.getStyleClass().add("section-title");
        VBox section = new VBox(10, label, grid);
        section.getStyleClass().add("section");
        return section;
    }

    /** Создаёт поле пути и кнопку системного выбора файла. */
    private HBox fileField(Stage stage, TextField field, String pattern, String title) {
        field.setPromptText(pattern);
        Button choose = new Button("Выбрать…");
        choose.setOnAction(event -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle(title);
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(title, pattern));
            var chosen = chooser.showOpenDialog(stage);
            if (chosen != null) {
                field.setText(chosen.getAbsolutePath());
            }
        });
        HBox.setHgrow(field, Priority.ALWAYS);
        HBox row = new HBox(8, field, choose);
        GridPane.setHgrow(row, Priority.ALWAYS);
        return row;
    }

    /** Готовит загрузку файлов. */
    private Callable<Campaign> campaignLoader() {
        String recipientsPath = recipients.getText();
        String bodyPath = body.getText();
        String topic = subject.getText();
        return () -> loadCampaign(recipientsPath, bodyPath, topic);
    }

    /** Проверяет пути, затем загружает CSV и текст. */
    private Campaign loadCampaign(String recipientsPath, String bodyPath, String topic) throws IOException {
        if (recipientsPath.isBlank() || bodyPath.isBlank()) {
            throw new IllegalArgumentException("Выберите оба входных файла.");
        }
        return Campaign.load(Path.of(recipientsPath), Path.of(bodyPath), topic);
    }

    /** Показывает первое письмо после проверки всей рассылки. */
    private void preview() {
        Callable<Campaign> load = campaignLoader();
        runTask("Проверяем файлы…", load, campaign -> {
            status.setText("Файлы проверены. Получателей: " + campaign.recipients().size());
            output.setText("Тема: " + campaign.subject() + "\n\n"
                    + campaign.messageFor(campaign.recipients().getFirst()));
        });
    }

    /** Считывает настройки и отправляет письма в фоновом потоке. */
    private void send() {
        Callable<Campaign> load = campaignLoader();
        String sender = from.getText();
        String secret = password.getText().replace(" ", "");
        SmtpSettings settings;
        try {
            if (sender.isBlank() || secret.isBlank()) {
                throw new IllegalArgumentException("Введите адрес Gmail и пароль приложения.");
            }
            settings = new SmtpSettings("smtp.gmail.com", 465, sender, SmtpSettings.Mode.TLS);
        } catch (IllegalArgumentException exception) {
            showError(exception);
            return;
        }
        password.clear();
        runTask("Проверяем файлы и подключаемся к Gmail…",
                () -> new Mailer().send(load.call(), settings, settings.from(), secret), result -> {
            status.setText("Отправка завершена.");
            output.setText(result.summary());
        });
    }

    /** Выполняет операцию в фоне. */
    private <T> void runTask(String progress, Callable<T> work, Consumer<T> onSuccess) {
        setWorking(true);
        status.setText(progress);
        output.clear();
        Task<T> task = new Task<>() {
            /** Выполняет операцию чтения или отправки. */
            @Override
            protected T call() throws Exception {
                return work.call();
            }
        };
        task.setOnSucceeded(event -> {
            setWorking(false);
            onSuccess.accept(task.getValue());
        });
        task.setOnFailed(event -> {
            setWorking(false);
            showError(task.getException());
        });
        Thread worker = new Thread(task, "mailer-worker");
        worker.setDaemon(true);
        worker.start();
    }

    /** Показывает ошибку и записывает безопасное сообщение в журнал. */
    private void showError(Throwable error) {
        status.setText("Операция завершилась с ошибкой.");
        String message = Main.errorMessage(error);
        output.setText(message);
        LOG.warn("{}", message);
    }

    /** Блокирует форму на время операции. */
    private void setWorking(boolean value) {
        working = value;
        form.setDisable(value);
        progressIndicator.setVisible(value);
    }
}
