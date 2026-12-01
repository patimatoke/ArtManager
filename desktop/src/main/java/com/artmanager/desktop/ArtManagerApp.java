package com.artmanager.desktop;

import javafx.application.Application;
import javafx.geometry.*;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

public class ArtManagerApp extends Application {
    private final ApiClient api = new ApiClient();
    private final Label message = new Label();

    @Override
    public void start(Stage stage) {
        Label title = new Label("ArtManager");
        title.setStyle("-fx-font-size:30px;-fx-font-weight:bold;-fx-text-fill:#563d52;");
        TextField name = new TextField();
        name.setPromptText("Name (for registration)");
        TextField email = new TextField();
        email.setPromptText("Email");
        PasswordField password = new PasswordField();
        password.setPromptText("Password (8+ characters)");
        ComboBox<String> role = new ComboBox<>();
        role.getItems().addAll("Client", "Artist");
        role.setValue("Client");

        Button register = new Button("Create account");
        Button login = new Button("Sign in");
        register.setMaxWidth(Double.MAX_VALUE);
        login.setMaxWidth(Double.MAX_VALUE);
        register.setOnAction(e -> {
            String json = "{\\"displayName\\":\\""+escape(name.getText())+"\\",\\"email\\":\\""+escape(email.getText())
                +"\\",\\"password\\":\\""+escape(password.getText())+"\\",\\"role\\":\\""
                +(role.getValue().equals("Artist") ? "ARTIST" : "CLIENT")+"\\"}";
            send("/api/auth/register", json);
        });
        login.setOnAction(e -> send("/api/auth/login",
            "{\\"email\\":\\""+escape(email.getText())+"\\",\\"password\\":\\""+escape(password.getText())+"\\"}"));

        VBox card = new VBox(12, title, new Label("A creative space for artists and clients"),
            name, email, password, new Label("I am joining as"), role, register, login, message);
        card.setPadding(new Insets(28));
        card.setMaxWidth(380);
        StackPane root = new StackPane(card);
        root.setPadding(new Insets(24));
        root.setStyle("-fx-background-color:linear-gradient(to bottom right,#f8eef3,#eeeafa);");
        stage.setTitle("ArtManager");
        stage.setMinWidth(520);
        stage.setMinHeight(620);
        stage.setScene(new Scene(root, 560, 650));
        stage.show();
    }

    private void send(String path, String json) {
        try {
            api.post(path, json);
            message.setStyle("-fx-text-fill:#26734d;");
            message.setText(path.endsWith("register")
                ? "Account created. You are signed in."
                : "Signed in successfully.");
        } catch (Exception ex) {
            message.setStyle("-fx-text-fill:#a32626;");
            message.setText("Request failed. Check server and input. " + ex.getMessage());
        }
    }

    private static String escape(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\").replace("\\"", "\\\\"").replace("\\n", "").replace("\\r", "");
    }

    public static void main(String[] args) {
        launch(args);
    }
}