package com.artmanager.desktop;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.*;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.shape.Circle;
import javafx.scene.chart.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;
import java.io.File;
import java.io.ByteArrayInputStream;
import java.util.*;
import java.math.BigDecimal;

public class ArtManagerApp extends Application {
    private final ApiClient api = new ApiClient();
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private Stage stage;
    private Map<String,Object> currentUser;
    private Long selectedOrderId;
    private Map<String,Object> selectedOrder;
    private final Label status = new Label();
    private List<Map<String,Object>> cachedOrders = new ArrayList<>();
    private TextField orderSearch;
    private ComboBox<String> orderStatusFilter;
    private ComboBox<String> orderSort;
    private VBox dashboardDetails;
    private Button notificationsButton;
    private Timeline notificationPolling;
    private ListView<Map<String,Object>> dashboardOrdersList;
    private Map<Long,Long> unreadNotificationsByOrder = new HashMap<>();

    @Override public void start(Stage stage) {
        this.stage = stage;
        stage.setTitle("ArtManager");
        stage.setMinWidth(900); stage.setMinHeight(650);
        status.getStyleClass().add("feedback");
        showAuth();
        stage.show();
    }

    private void showAuth() {
        Label title = new Label("ArtManager");
        title.setStyle("-fx-font-size:32px;-fx-font-weight:bold;-fx-text-fill:#563d52;");
        TextField name = field("Имя (для регистрации)");
        TextField email = field("Электронная почта");
        PasswordField password = new PasswordField(); password.setPromptText("Пароль (не менее 8 символов)");
        PasswordField invite = new PasswordField(); invite.setPromptText("Код приглашения художника (если есть)");
        ComboBox<String> role = new ComboBox<>();
        role.getItems().addAll("Клиент", "Художник"); role.setValue("Клиент");
        role.setOnAction(e -> invite.setVisible(role.getValue().equals("Художник")));
        invite.setVisible(false); invite.setManaged(false);
        role.setOnAction(e -> { boolean artist=role.getValue().equals("Художник"); invite.setVisible(artist); invite.setManaged(artist); });
        Label info = new Label("Войдите или создайте аккаунт");
        Button register = new Button("Создать аккаунт");
        Button login = new Button("Войти");
        Button forgotPassword = new Button("Забыли пароль?");
        register.setMaxWidth(Double.MAX_VALUE); login.setMaxWidth(Double.MAX_VALUE);
        forgotPassword.setMaxWidth(Double.MAX_VALUE);
        forgotPassword.setOnAction(e -> showPasswordReset(email.getText(), info));
        register.setOnAction(e -> runAsync(() -> {
            Map<String,Object> request = new LinkedHashMap<>();
            request.put("displayName", name.getText()); request.put("email", email.getText());
            request.put("password", password.getText());
            request.put("role", role.getValue().equals("Художник") ? "ARTIST" : "CLIENT");
            if (!invite.getText().isBlank()) request.put("artistRegistrationCode", invite.getText());
            Map<String,Object> response=api.post("/api/auth/register", request);
            return response;
        }, response -> { acceptLogin(response); showDashboard(); }, info));
        login.setOnAction(e -> runAsync(() -> api.post("/api/auth/login",
            Map.of("email",email.getText(),"password",password.getText())),
            response -> { acceptLogin(response); showDashboard(); }, info));
        VBox card = new VBox(13,title,new Label("Творческое пространство для художников и клиентов"),
            name,email,password,role,invite,register,login,forgotPassword,info);
        card.setPadding(new Insets(34)); card.setMaxWidth(430);
        card.getStyleClass().add("auth-card");
        StackPane root = new StackPane(card); root.setPadding(new Insets(25));
        root.getStyleClass().add("auth-root");
        Scene scene = new Scene(root, 1000, 700);
        applyTheme(scene);
        stage.setScene(scene);
    }


    private void showPasswordReset(String initialEmail, Label feedback) {
        TextInputDialog emailDialog = new TextInputDialog(initialEmail == null ? "" : initialEmail.trim());
        emailDialog.setTitle("Восстановление пароля");
        emailDialog.setHeaderText("Укажи почту своего аккаунта");
        emailDialog.setContentText("Электронная почта:");
        Optional<String> emailValue = emailDialog.showAndWait();
        if (emailValue.isEmpty() || emailValue.get().isBlank()) return;

        String resetEmail = emailValue.get().trim();
        runAsync(() -> api.post("/api/auth/password-reset/request", Map.of("email", resetEmail)),
            response -> {
                feedback.setText("Если аккаунт существует, код отправлен на почту.");
                TextInputDialog codeDialog = new TextInputDialog();
                codeDialog.setTitle("Код подтверждения");
                codeDialog.setHeaderText("Проверь почту");
                codeDialog.setContentText("Введи шестизначный код:");
                Optional<String> codeValue = codeDialog.showAndWait();
                if (codeValue.isEmpty() || codeValue.get().isBlank()) return;

                String resetCode = codeValue.get().trim();
                Dialog<ButtonType> passwordDialog = new Dialog<>();
                passwordDialog.initOwner(stage);
                passwordDialog.setTitle("Новый пароль");
                passwordDialog.setHeaderText("Придумай новый пароль");
                PasswordField newPassword = new PasswordField();
                newPassword.setPromptText("Новый пароль (минимум 8 символов)");
                PasswordField confirmPassword = new PasswordField();
                confirmPassword.setPromptText("Повтори новый пароль");
                VBox fields = new VBox(10, newPassword, confirmPassword);
                fields.setPadding(new Insets(12));
                DialogPane pane = passwordDialog.getDialogPane();
                pane.setContent(fields);
                pane.getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
                passwordDialog.setResultConverter(button -> button);
                Optional<ButtonType> choice = passwordDialog.showAndWait();
                if (choice.isEmpty() || choice.get() != ButtonType.OK) return;

                String passwordValue = newPassword.getText();
                String confirmation = confirmPassword.getText();
                if (passwordValue.length() < 8 || passwordValue.length() > 72) {
                    feedback.setText("Пароль должен содержать от 8 до 72 символов.");
                    return;
                }
                if (!passwordValue.equals(confirmation)) {
                    feedback.setText("Пароли не совпадают. Попробуй ещё раз.");
                    return;
                }
                runAsync(() -> api.post("/api/auth/password-reset/confirm",
                    Map.of("email", resetEmail, "code", resetCode, "newPassword", passwordValue)),
                    result -> feedback.setText("Пароль изменён! Теперь можно войти с новым паролем."),
                    feedback);
            }, feedback);
    }

    private void acceptLogin(Map<String,Object> response) {
        api.setAccessToken(String.valueOf(response.get("token")));
        currentUser = (Map<String,Object>) response.get("user");
    }

    private void showDashboard() {
        Label heading = new Label("ArtManager");
        heading.setStyle("-fx-font-size:25px;-fx-font-weight:bold;-fx-text-fill:#563d52;");
        Label userLabel = new Label(currentUser.get("displayName") + " · " + currentUser.get("role"));
        Button profile = new Button("Профиль");
        profile.setOnAction(e -> { if (dashboardDetails != null) showProfile(dashboardDetails, userLabel); });
        Button logout = new Button("Выйти");
        logout.setOnAction(e -> { stopNotificationPolling(); api.clearAccessToken(); currentUser=null; selectedOrderId=null; dashboardDetails=null; showAuth(); });
        Button notifications = new Button("Уведомления");
        notifications.setOnAction(e -> { if (dashboardDetails != null) showNotifications(dashboardDetails, notifications); });
        HBox top = new HBox(15,heading,new Region(),userLabel,profile,notifications,logout);
        top.getStyleClass().add("topbar");
        top.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(top.getChildren().get(1),Priority.ALWAYS);
        ListView<Map<String,Object>> ordersList = new ListView<>();
        dashboardOrdersList = ordersList;
        ordersList.setPrefWidth(330);
        ordersList.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(Map<String,Object> item, boolean empty) {
                super.updateItem(item,empty);
                setText(null);
                if (empty || item == null) { setGraphic(null); return; }
                Label orderTitle = new Label("#" + item.get("id") + " · " + item.get("title"));
                orderTitle.setWrapText(true);
                orderTitle.setStyle("-fx-text-fill:#e4dbe0;-fx-font-size:13px;-fx-font-weight:bold;");
                Label statusChip = new Label(orderStatusText(String.valueOf(item.get("status"))));
                statusChip.setStyle(orderStatusStyle(String.valueOf(item.get("status"))));
                Label priorityChip = new Label("Приоритет " + item.getOrDefault("priority",3) + "/5");
                priorityChip.setStyle("-fx-text-fill:#c4a6b2;-fx-font-size:10px;-fx-background-color:#35212a;-fx-background-radius:10;-fx-padding:3 7 3 7;");
                Long orderId = item.get("id") instanceof Number ? ((Number)item.get("id")).longValue() : null;
                long unread = orderId == null ? 0 : unreadNotificationsByOrder.getOrDefault(orderId,0L);
                Label unreadChip = new Label(unread > 0 ? "● " + unread + " новых" : "");
                unreadChip.setVisible(unread > 0); unreadChip.setManaged(unread > 0);
                unreadChip.setStyle("-fx-text-fill:#f0c4d0;-fx-font-size:10px;-fx-font-weight:bold;-fx-background-color:#482b36;-fx-background-radius:9;-fx-padding:3 7 3 7;");
                HBox chips = new HBox(6,statusChip,priorityChip,unreadChip);
                String counterpart = "ARTIST".equals(currentUser.get("role"))
                    ? "Клиент: " + Objects.toString(item.get("clientName"), "—")
                    : "Художник: " + Objects.toString(item.get("artistName"), "Не назначен");
                Label person = new Label(counterpart);
                person.setStyle("-fx-text-fill:#a994a0;-fx-font-size:11px;");
                String due = item.get("dueDate") == null ? "Срок не назначен" : "Срок: " + item.get("dueDate");
                Label deadline = new Label(due);
                deadline.setStyle("-fx-text-fill:" + (item.get("dueDate") != null && isOverdue(item) && isActive(item) ? "#d29aa5" : "#81747b") + ";-fx-font-size:10px;");
                VBox card = new VBox(6,orderTitle,chips,person,deadline);
                card.setPadding(new Insets(10,9,10,9));
                card.setStyle("-fx-background-color:#1d191e;-fx-background-radius:10;-fx-border-color:#40313a;-fx-border-radius:10;");
                setGraphic(card);
            }
        });
        VBox details = new VBox(10);
        dashboardDetails = details;
        notificationsButton = notifications;
        refreshNotificationCount(notifications);
        startNotificationPolling(notifications);
        orderSearch = field("Название, клиент или номер заказа");
        orderStatusFilter = new ComboBox<>();
        orderStatusFilter.getItems().addAll("Все статусы", "NEW", "ACCEPTED", "IN_PROGRESS",
            "WAITING_FOR_CLIENT", "COMPLETED", "CANCELLED");
        orderStatusFilter.setValue("Все статусы");
        orderSort = new ComboBox<>();
        orderSort.getItems().addAll("Сначала новые", "Сначала старые", "По названию", "Ближайший срок", "Высокий приоритет");
        orderSort.setValue("Сначала новые");
        orderSearch.textProperty().addListener((o,old,value) -> applyOrderFilters(ordersList));
        orderStatusFilter.setOnAction(e -> applyOrderFilters(ordersList));
        orderSort.setOnAction(e -> applyOrderFilters(ordersList));
        VBox filters = new VBox(7, new Label("Поиск заказов"), orderSearch,
            new Label("Статус"), orderStatusFilter, new Label("Сортировка"), orderSort);
        Button refresh = new Button("Обновить список");
        refresh.setOnAction(e -> loadOrders(ordersList,details));
        if ("CLIENT".equals(currentUser.get("role"))) {
            Button create = new Button("＋ Новый заказ");
            create.setOnAction(e -> showCreateOrder(ordersList,details));
            Button gallery = new Button("Галерея");
            gallery.setOnAction(e -> showGallery(details));
            Button artists = new Button("Художники");
            artists.setOnAction(e -> showArtists(ordersList, details));
            Button favoriteArtists = new Button("♥ Избранные художники");
            favoriteArtists.setOnAction(e -> showFavoriteArtists(details, ordersList));
            Button savedArtworks = new Button("♡ Сохранённые работы");
            savedArtworks.setOnAction(e -> showSavedArtworks(details));
            Button history = new Button("История заказов");
            history.setOnAction(e -> showOrderHistory(details));
            VBox actions = new VBox(8, new HBox(8,refresh,create), new HBox(8,gallery,artists),
                new HBox(8,favoriteArtists,savedArtworks), history);
            VBox left = new VBox(14,actions,filters,ordersList); left.getStyleClass().add("sidebar"); VBox.setVgrow(ordersList,Priority.ALWAYS);
            ordersList.getSelectionModel().selectedItemProperty().addListener((o,old,item)->{ if(item!=null) showOrder(item,details); });
            BorderPane root = new BorderPane(); root.setTop(top); BorderPane.setMargin(top,new Insets(18));
            root.setLeft(left); BorderPane.setMargin(left,new Insets(12,10,15,18)); root.setCenter(details);
            details.getStyleClass().add("content-panel");
            BorderPane.setMargin(details,new Insets(15,18,15,10));
            Scene scene = new Scene(root, 1180, 780); applyTheme(scene); stage.setScene(scene);
        } else {
            Button overview = new Button("Обзор");
            overview.setOnAction(e -> showArtistOverview(details));
            Button calendar = new Button("Календарь заказов");
            calendar.setOnAction(e -> showArtistCalendar(details));
            Button managePrices = new Button("Прайс-лист");
            managePrices.setOnAction(e -> showPriceManager(details));
            Button manageCoupons = new Button("Промокоды");
            manageCoupons.setOnAction(e -> showPromoCodeManager(details));
            Button regularClients = new Button("Постоянные клиенты");
            regularClients.setOnAction(e -> showRegularClientManager(details));
            Button gallery = new Button("Галерея");
            gallery.setOnAction(e -> showGallery(details));
            Button finance = new Button("Финансы");
            finance.setOnAction(e -> showFinance(details));
            Button faq = new Button("FAQ и помощь");
            faq.setOnAction(e -> showFaq(details, null, true));
            VBox left = new VBox(14,refresh,overview,calendar,managePrices,manageCoupons,regularClients,finance,gallery,faq,filters,ordersList); left.getStyleClass().add("sidebar"); VBox.setVgrow(ordersList,Priority.ALWAYS);
            ordersList.getSelectionModel().selectedItemProperty().addListener((o,old,item)->{ if(item!=null) showOrder(item,details); });
            BorderPane root = new BorderPane(); root.setTop(top); BorderPane.setMargin(top,new Insets(18));
            root.setLeft(left); BorderPane.setMargin(left,new Insets(12,10,15,18)); root.setCenter(details);
            details.getStyleClass().add("content-panel");
            BorderPane.setMargin(details,new Insets(15,18,15,10));
            Scene scene = new Scene(root, 1180, 780); applyTheme(scene); stage.setScene(scene);
        }
        loadOrders(ordersList,details);
    }

    private void loadOrders(ListView<Map<String,Object>> list, VBox details) {
        runAsync(() -> mapper.readValue(api.get("/api/orders"), new TypeReference<List<Map<String,Object>>>(){}),
            result -> {
                cachedOrders = new ArrayList<>(result);
                applyOrderFilters(list);
                if (result.isEmpty()) details.getChildren().setAll(new Label("Пока заказов нет."));
            }, status);
    }

    private void applyOrderFilters(ListView<Map<String,Object>> list) {
        if (orderSearch == null || orderStatusFilter == null || orderSort == null) return;
        String query = orderSearch.getText() == null ? "" : orderSearch.getText().trim().toLowerCase(Locale.ROOT);
        String selectedStatus = orderStatusFilter.getValue();
        List<Map<String,Object>> filtered = new ArrayList<>();
        for (Map<String,Object> order : cachedOrders) {
            String id = String.valueOf(order.get("id"));
            String title = String.valueOf(order.get("title")).toLowerCase(Locale.ROOT);
            String client = String.valueOf(order.get("clientName")).toLowerCase(Locale.ROOT);
            String orderStatus = String.valueOf(order.get("status"));
            boolean matchesQuery = query.isEmpty() || id.contains(query) || title.contains(query) || client.contains(query);
            boolean matchesStatus = selectedStatus == null || selectedStatus.equals("Все статусы")
                || selectedStatus.equals(orderStatus);
            if (matchesQuery && matchesStatus) filtered.add(order);
        }
        String sort = orderSort.getValue();
        if ("Сначала старые".equals(sort)) {
            filtered.sort(Comparator.comparingLong(o -> ((Number)o.get("id")).longValue()));
        } else if ("По названию".equals(sort)) {
            filtered.sort(Comparator.comparing(o -> String.valueOf(o.get("title")), String.CASE_INSENSITIVE_ORDER));
        } else if ("Ближайший срок".equals(sort)) {
            filtered.sort(Comparator.comparing(o -> o.get("dueDate") == null ? "9999-12-31" : String.valueOf(o.get("dueDate"))));
        } else if ("Высокий приоритет".equals(sort)) {
            filtered.sort(Comparator.comparingInt(o -> -((Number)o.getOrDefault("priority",3)).intValue()));
        } else {
            filtered.sort((a,b) -> Long.compare(((Number)b.get("id")).longValue(), ((Number)a.get("id")).longValue()));
        }
        list.getItems().setAll(filtered);
    }


    private void showArtistOverview(VBox details) {
        long total = cachedOrders.size();
        long active = cachedOrders.stream().filter(o -> List.of("NEW","ACCEPTED","IN_PROGRESS","WAITING_FOR_CLIENT")
            .contains(String.valueOf(o.get("status")))).count();
        long inProgress = countOrders("IN_PROGRESS");
        long waiting = countOrders("WAITING_FOR_CLIENT");
        long completed = countOrders("COMPLETED");
        long overdue = cachedOrders.stream().filter(o -> isActive(o) && isOverdue(o)).count();
        long dueSoon = cachedOrders.stream().filter(o -> isActive(o) && isDueSoon(o)).count();

        Label heading = new Label("Рабочее пространство художника");
        heading.setStyle("-fx-font-size:22px;-fx-font-weight:bold;");
        Label subtitle = new Label("Краткая сводка по заказам и текущей загрузке.");
        HBox first = new HBox(12,
            metricCard("Всего заказов", total),
            metricCard("Активные", active),
            metricCard("В работе", inProgress));
        HBox second = new HBox(12,
            metricCard("Ждут клиента", waiting),
            metricCard("Завершено", completed),
            metricCard("Скоро срок", dueSoon));
        VBox warning = metricCard("Просрочено", overdue);
        warning.setStyle("-fx-background-color:#38232b;-fx-background-radius:10;-fx-padding:16;");
        Label note = new Label("Просроченным считается активный заказ, у которого плановая дата уже прошла.");
        note.setWrapText(true);
        Button refresh = new Button("Обновить статистику");
        refresh.setOnAction(e -> runAsync(
            () -> mapper.readValue(api.get("/api/orders"), new TypeReference<List<Map<String,Object>>>(){}),
            rows -> { cachedOrders = new ArrayList<>(rows); showArtistOverview(details); }, status));
        details.getChildren().setAll(heading,subtitle,first,second,warning,note,refresh,status);
    }

    private VBox metricCard(String caption, long value) {
        Label number = new Label(String.valueOf(value));
        number.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:#d8cfd2;");
        Label name = new Label(caption);
        name.setStyle("-fx-text-fill:#b49aa5;");
        VBox card = new VBox(7,number,name);
        card.setMinWidth(145);
        card.setPadding(new Insets(16));
        card.setStyle("-fx-background-color:#1d191e;-fx-background-radius:10;");
        return card;
    }

    private long countOrders(String wantedStatus) {
        return cachedOrders.stream().filter(o -> wantedStatus.equals(String.valueOf(o.get("status")))).count();
    }

    private boolean isActive(Map<String,Object> order) {
        return List.of("NEW","ACCEPTED","IN_PROGRESS","WAITING_FOR_CLIENT")
            .contains(String.valueOf(order.get("status")));
    }

    private boolean isOverdue(Map<String,Object> order) {
        java.time.LocalDate date = orderDate(order);
        return date != null && date.isBefore(java.time.LocalDate.now());
    }

    private boolean isDueSoon(Map<String,Object> order) {
        java.time.LocalDate date = orderDate(order);
        java.time.LocalDate today = java.time.LocalDate.now();
        return date != null && !date.isBefore(today) && !date.isAfter(today.plusDays(7));
    }

    private java.time.LocalDate orderDate(Map<String,Object> order) {
        Object value = order.get("dueDate");
        if (value == null || String.valueOf(value).isBlank()) return null;
        try { return java.time.LocalDate.parse(String.valueOf(value)); }
        catch (java.time.format.DateTimeParseException ex) { return null; }
    }

    private void showFinance(VBox details) {
        Label heading = new Label("Финансовый кабинет");
        heading.setStyle("-fx-font-size:22px;-fx-font-weight:bold;");
        Label feedback = new Label();
        Button refresh = new Button("Обновить финансовые данные");
        HBox first = new HBox(12), second = new HBox(12);
        CategoryAxis xAxis = new CategoryAxis(); xAxis.setLabel("Месяц");
        NumberAxis yAxis = new NumberAxis(); yAxis.setLabel("Получено, ₽");
        BarChart<String, Number> chart = new BarChart<>(xAxis, yAxis);
        chart.setTitle("Поступления за последние 6 месяцев"); chart.setLegendVisible(false); chart.setAnimated(false); chart.setPrefHeight(300);
        ListView<Map<String,Object>> types = new ListView<>(); types.setPrefHeight(130);
        types.setCellFactory(v -> new ListCell<>() { @Override protected void updateItem(Map<String,Object> item, boolean empty) { super.updateItem(item, empty); setText(empty || item == null ? null : item.get("orderType") + " · " + money(item.get("received")) + " ₽"); } });
        ListView<Map<String,Object>> balances = new ListView<>(); balances.setPrefHeight(190);
        balances.setCellFactory(v -> new ListCell<>() { @Override protected void updateItem(Map<String,Object> item, boolean empty) { super.updateItem(item, empty); if (empty || item == null) setText(null); else setText("#" + item.get("id") + " · " + item.get("title") + "\nКлиент: " + item.get("clientName") + " · " + item.get("status") + "\nОплачено: " + money(item.get("paidAmount")) + " ₽ из " + money(item.get("agreedPrice")) + " ₽ · Остаток: " + money(item.get("balance")) + " ₽"); } });
        ListView<Map<String,Object>> payments = new ListView<>(); payments.setPrefHeight(190);
        payments.setCellFactory(v -> new ListCell<>() { @Override protected void updateItem(Map<String,Object> item, boolean empty) { super.updateItem(item, empty); setText(empty || item == null ? null : money(item.get("amount")) + " ₽ · " + item.get("title") + " · " + item.get("clientName") + "\n" + item.get("paidAt")); } });
        Runnable reload = () -> runAsync(() -> api.getObject("/api/finance"), data -> {
            first.getChildren().setAll(metricCard("Получено за всё время", money(data.get("totalReceived")) + " ₽"), metricCard("Получено в этом месяце", money(data.get("monthReceived")) + " ₽"));
            second.getChildren().setAll(metricCard("Ожидает оплаты", money(data.get("outstanding")) + " ₽"), metricCard("Заказов с долгом", String.valueOf(data.get("ordersWithBalance"))));
            XYChart.Series<String,Number> series = new XYChart.Series<>();
            for (Map<String,Object> point : (List<Map<String,Object>>) data.get("monthly")) series.getData().add(new XYChart.Data<>(String.valueOf(point.get("month")), number(point.get("received"))));
            chart.getData().setAll(series);
            types.getItems().setAll((List<Map<String,Object>>) data.get("byOrderType"));
            balances.getItems().setAll((List<Map<String,Object>>) data.get("orders"));
            payments.getItems().setAll((List<Map<String,Object>>) data.get("recentPayments"));
            feedback.setText("Данные обновлены. Каждое поступление сохраняется в истории отдельно.");
        }, feedback);
        refresh.setOnAction(e -> reload.run());
        details.getChildren().setAll(heading, refresh, first, second, chart, new Label("Доход по типам работ"), types, new Label("Заказы и ожидаемые оплаты"), balances, new Label("Последние поступления"), payments, feedback);
        reload.run();
    }

    private VBox metricCard(String caption, String value) {
        Label number = new Label(value); number.setStyle("-fx-font-size:27px;-fx-font-weight:bold;-fx-text-fill:#d8cfd2;");
        Label name = new Label(caption); name.setStyle("-fx-text-fill:#b49aa5;");
        VBox card = new VBox(7, number, name); card.setMinWidth(145); card.setPadding(new Insets(16));
        card.setStyle("-fx-background-color:#1d191e;-fx-background-radius:10;"); return card;
    }
    private String money(Object value) { return number(value).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }
    private BigDecimal number(Object value) { if (value == null) return BigDecimal.ZERO; if (value instanceof BigDecimal amount) return amount; if (value instanceof Number n) return new BigDecimal(n.toString()); try { return new BigDecimal(String.valueOf(value)); } catch (NumberFormatException ex) { return BigDecimal.ZERO; } }
    private void showArtistCalendar(VBox details) {
        Label heading = new Label("Календарь заказов");
        heading.setStyle("-fx-font-size:22px;-fx-font-weight:bold;");
        Label hint = new Label("Выберите дату, чтобы увидеть заказы, запланированные на этот день.");
        DatePicker datePicker = new DatePicker(java.time.LocalDate.now());
        ListView<Map<String,Object>> dayOrders = new ListView<>();
        dayOrders.setPrefHeight(360);
        dayOrders.setCellFactory(view -> new ListCell<>() {
            @Override protected void updateItem(Map<String,Object> item, boolean empty) {
                super.updateItem(item,empty);
                if (empty || item == null) setText(null);
                else setText("#"+item.get("id")+" · "+item.get("title")+"\\n"+
                    item.get("status")+" · Приоритет "+item.getOrDefault("priority",3)+"/5 · "+item.get("clientName"));
            }
        });
        Label count = new Label();
        Runnable update = () -> {
            java.time.LocalDate selected = datePicker.getValue();
            List<Map<String,Object>> matches = cachedOrders.stream()
                .filter(o -> selected != null && selected.equals(orderDate(o)))
                .sorted(Comparator.comparingInt(o -> -((Number)o.getOrDefault("priority",3)).intValue()))
                .toList();
            dayOrders.getItems().setAll(matches);
            count.setText(matches.isEmpty() ? "На эту дату заказов нет." : "Заказов на выбранную дату: "+matches.size());
        };
        datePicker.setOnAction(e -> update.run());
        Button refresh = new Button("Обновить календарь");
        refresh.setOnAction(e -> runAsync(
            () -> mapper.readValue(api.get("/api/orders"), new TypeReference<List<Map<String,Object>>>(){}),
            rows -> { cachedOrders = new ArrayList<>(rows); update.run(); }, status));
        Label upcomingTitle = new Label("Ближайшие запланированные заказы");
        ListView<Map<String,Object>> upcoming = new ListView<>();
        upcoming.setPrefHeight(190);
        upcoming.setCellFactory(view -> new ListCell<>() {
            @Override protected void updateItem(Map<String,Object> item, boolean empty) {
                super.updateItem(item,empty);
                if (empty || item == null) setText(null);
                else setText(String.valueOf(item.get("dueDate"))+" · #"+item.get("id")+" · "+item.get("title"));
            }
        });
        List<Map<String,Object>> planned = cachedOrders.stream().filter(o -> orderDate(o) != null)
            .sorted(Comparator.comparing(this::orderDate)).toList();
        upcoming.getItems().setAll(planned);
        details.getChildren().setAll(heading,hint,new HBox(10,new Label("Дата:"),datePicker,refresh),
            count,dayOrders,upcomingTitle,upcoming,status);
        update.run();
    }

    private void showCreateOrder(ListView<Map<String,Object>> list, VBox details) {
        showCreateOrder(list, details, null);
    }

    private void showCreateOrder(ListView<Map<String,Object>> list, VBox details, Long preselectedArtistId) {
        TextField title=field("Название заказа");
        ComboBox<String> type=new ComboBox<>(); type.getItems().addAll("SKETCH","LINEART","FULL_COLOR","FULL_ILLUSTRATION"); type.setValue("FULL_COLOR");
        ComboBox<String> background=new ComboBox<>(); background.getItems().addAll("NONE","DETAILED"); background.setValue("NONE");
        TextArea description=new TextArea(); description.setPromptText("Опишите желаемый рисунок"); description.setPrefRowCount(5);
        TextArea character=new TextArea(); character.setPromptText("Описание персонажа (необязательно)"); character.setPrefRowCount(3);
        TextField couponCode=field("Промокод (необязательно)");
        ComboBox<String> artistChoice=new ComboBox<>(); artistChoice.setPromptText("Выберите художника");
        Map<String,Long> artistIds=new HashMap<>();
        runAsync(()->mapper.readValue(api.get("/api/artists"),new TypeReference<List<Map<String,Object>>>(){}),rows->{
            artistChoice.getItems().clear(); artistIds.clear();
            for(Map<String,Object> artist:rows){String label=String.valueOf(artist.get("displayName"))+" · #"+artist.get("id");artistChoice.getItems().add(label);artistIds.put(label,((Number)artist.get("id")).longValue());
                if(preselectedArtistId!=null && preselectedArtistId.equals(((Number)artist.get("id")).longValue())) artistChoice.setValue(label);
            }
        },status);
        ComboBox<String> priceChoice=new ComboBox<>(); priceChoice.setPromptText("Выберите услугу из прайс-листа");
        Map<String,Long> priceIds=new HashMap<>(); Label priceInfo=new Label("Стоимость не выбрана");
        priceChoice.setOnAction(e->priceInfo.setText(priceChoice.getValue()==null?"Стоимость не выбрана":"Выбрано: "+priceChoice.getValue()));
        Runnable reloadPrices=()->{
            String selectedArtist=artistChoice.getValue();
            if(selectedArtist==null){priceChoice.getItems().clear();priceIds.clear();priceChoice.setPromptText("Сначала выберите художника");return;}
            Long selectedArtistId=artistIds.get(selectedArtist);
            if(selectedArtistId==null)return;
            runAsync(()->mapper.readValue(api.get("/api/artists/"+selectedArtistId+"/prices"),new TypeReference<List<Map<String,Object>>>(){}),rows->{
                String previous=priceChoice.getValue();priceChoice.getItems().clear();priceIds.clear();
                for(Map<String,Object> item:rows)if(item.get("orderType").equals(type.getValue())&&item.get("backgroundType").equals(background.getValue())){
                    String label=item.get("title")+" — "+(Boolean.TRUE.equals(item.get("discountActive"))?item.get("effectivePrice")+" ₽ (−"+item.get("discountPercent")+"%, было "+item.get("price")+" ₽)":item.get("price")+" ₽");priceChoice.getItems().add(label);priceIds.put(label,((Number)item.get("id")).longValue());}
                if(previous!=null&&priceIds.containsKey(previous))priceChoice.setValue(previous);else priceChoice.setValue(null);
                if(priceChoice.getItems().isEmpty())priceChoice.setPromptText("У этого художника пока нет услуги для выбранных параметров");
            },status);
        };
        artistChoice.setOnAction(e->reloadPrices.run());type.setOnAction(e->reloadPrices.run());background.setOnAction(e->reloadPrices.run());
        Button save=new Button("Отправить заказ"); Label feedback=new Label();
        save.setOnAction(e->runAsync(()->{
            if(artistChoice.getValue()==null) throw new IllegalStateException("Сначала выберите художника.");
            Map<String,Object> request=new LinkedHashMap<>();request.put("title",title.getText());request.put("artistId",artistIds.get(artistChoice.getValue()));request.put("orderType",type.getValue());
            request.put("backgroundType",background.getValue());request.put("description",description.getText());request.put("characterDetails",character.getText());
            if(priceChoice.getValue()!=null)request.put("priceItemId",priceIds.get(priceChoice.getValue()));
            if(!couponCode.getText().isBlank())request.put("couponCode",couponCode.getText().trim());
            return api.post("/api/orders",request);
        },response->{feedback.setText("Заказ создан!");loadOrders(list,details);},feedback));
        details.getChildren().setAll(new Label("Новый заказ"),title,new Label("Тип работы"),type,
            new Label("Художник"),artistChoice,new Label("Фон"),background,new Label("Стоимость"),priceChoice,priceInfo,description,character,new Label("Промокод"),couponCode,save,feedback);
    }

    private String orderStatusText(String status) {
        return switch (status) {
            case "NEW" -> "Новый";
            case "ACCEPTED" -> "Принят";
            case "IN_PROGRESS" -> "В работе";
            case "WAITING_FOR_CLIENT" -> "Ждём клиента";
            case "COMPLETED" -> "Завершён";
            case "CANCELLED" -> "Отменён";
            default -> status;
        };
    }

    private String orderStatusStyle(String status) {
        String background = switch (status) {
            case "NEW" -> "#3b3038";
            case "ACCEPTED" -> "#3b3038";
            case "IN_PROGRESS" -> "#482b36";
            case "WAITING_FOR_CLIENT" -> "#493b2d";
            case "COMPLETED" -> "#293b32";
            case "CANCELLED" -> "#3b292d";
            default -> "#35212a";
        };
        return "-fx-background-color:" + background + ";-fx-text-fill:#e0d6da;-fx-font-size:10px;-fx-background-radius:10;-fx-padding:4 8 4 8;-fx-font-weight:bold;";
    }

    private void showOrder(Map<String,Object> order, VBox details) {
        selectedOrder=order; selectedOrderId=((Number)order.get("id")).longValue();
        Label title=new Label("#"+selectedOrderId+" · "+order.get("title"));
        title.setStyle("-fx-font-size:23px;-fx-font-weight:bold;-fx-text-fill:#e4dbe0;");
        Label statusChip = new Label(orderStatusText(String.valueOf(order.get("status"))));
        statusChip.setStyle(orderStatusStyle(String.valueOf(order.get("status"))));
        Label priorityChip = new Label("Приоритет " + order.getOrDefault("priority",3) + "/5");
        priorityChip.setStyle("-fx-text-fill:#c4a6b2;-fx-background-color:#35212a;-fx-background-radius:10;-fx-padding:4 9 4 9;");
        Label dueChip = new Label(order.get("dueDate") == null ? "Срок не установлен" :
            (isActive(order) && isOverdue(order) ? "Просрочен · " : "Срок · ") + order.get("dueDate"));
        dueChip.setStyle("-fx-text-fill:" + (isActive(order) && isOverdue(order) ? "#d29aa5" : "#b49aa5") +
            ";-fx-background-color:#211b21;-fx-background-radius:10;-fx-padding:4 9 4 9;");
        HBox orderMeta = new HBox(8,statusChip,priorityChip,dueChip);
        Label data=new Label("Клиент: "+order.get("clientName")+"\nХудожник: "+Objects.toString(order.get("artistName"),"Не назначен")+
            "\nТип: "+order.get("orderType")+"\nФон: "+order.get("backgroundType")+
            "\nСтоимость: "+(order.get("agreedPrice")==null?"не указана":order.get("agreedPrice")+" ₽")+
            (order.get("couponCode")==null?"":"\nПромокод: "+order.get("couponCode")+" · −"+order.get("couponDiscountPercent")+"% (−"+order.get("couponDiscountAmount")+" ₽)")+
            "\nОписание: "+order.get("description")+"\nПерсонаж: "+Objects.toString(order.get("characterDetails"),"—"));
        data.setWrapText(true);
        data.setStyle("-fx-text-fill:#cfc4ca;-fx-padding:10;-fx-background-color:#1d191e;-fx-background-radius:10;");
        final Long id = selectedOrderId;
        VBox box=new VBox(10); box.setPadding(new Insets(10));
        ScrollPane messageScroll=new ScrollPane(box);
        messageScroll.setFitToWidth(true); messageScroll.setPrefHeight(260);
        messageScroll.setStyle("-fx-background:#121013;-fx-background-color:#121013;");
        TextArea messageText=new TextArea(); messageText.setPromptText("Напишите сообщение..."); messageText.setPrefRowCount(2);
        ComboBox<String> messageType=new ComboBox<>();
        messageType.getItems().add("Сообщение");
        if ("CLIENT".equals(currentUser.get("role"))) messageType.getItems().add("Запрос на исправления");
        messageType.setValue("Сообщение");
        Button send=new Button("Отправить");
        send.setDisable(true);
        messageText.textProperty().addListener((obs,old,value)->send.setDisable(value==null||value.isBlank()));
        send.setOnAction(e -> {
            String body=messageText.getText().trim();
            if(body.isEmpty()) return;
            String type="Запрос на исправления".equals(messageType.getValue()) ? "REVISION_REQUEST" : "COMMENT";
            runAsync(() -> api.post("/api/orders/"+id+"/messages",
                Map.of("type",type,"body",body)),
                saved -> { messageText.clear(); loadMessages(id,box); refreshNotificationCount(notificationsButton); },
                status);
        });
        Button attach=new Button("Прикрепить референс");
        attach.setOnAction(e -> {
            FileChooser chooser=new FileChooser(); chooser.setTitle("Выберите изображение");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Изображения","*.png","*.jpg","*.jpeg","*.webp"));
            File file=chooser.showOpenDialog(stage);
            if(file!=null) runAsync(() -> { api.upload("/api/orders/"+selectedOrderId+"/references",file.toPath()); return true; },
                r -> status.setText("Референс прикреплён."),status);
        });
        VBox refsBox=new VBox(4);
        Button refreshRefs=new Button("Показать референсы");
        refreshRefs.setOnAction(e -> loadReferences(selectedOrderId,refsBox));
        VBox attachmentsBox=new VBox(4);
        Button addAttachment=new Button("Прикрепить файл к переписке");
        addAttachment.setOnAction(e -> {
            FileChooser chooser=new FileChooser(); chooser.setTitle("Выберите файл для переписки");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                "Изображения и PDF","*.png","*.jpg","*.jpeg","*.webp","*.pdf"));
            File file=chooser.showOpenDialog(stage);
            if(file!=null) runAsync(() -> { api.upload("/api/orders/"+selectedOrderId+"/attachments",file.toPath()); return true; },
                r -> { status.setText("Файл прикреплён к переписке."); loadAttachments(selectedOrderId,attachmentsBox); },status);
        });
        Button refreshAttachments=new Button("Обновить вложения");
        refreshAttachments.setOnAction(e -> loadAttachments(selectedOrderId,attachmentsBox));
        VBox historyBox=new VBox(4);
        Button history=new Button("История статусов");
        history.setOnAction(e -> loadHistory(selectedOrderId,historyBox));
        VBox controls=new VBox(6);
        if ("ARTIST".equals(currentUser.get("role"))) {
            Label paymentHeading = new Label("Учёт оплаты");
            paymentHeading.setStyle("-fx-font-weight:bold;");
            Label paymentInfo = new Label("Загрузка информации об оплатах...");
            TextField paymentAmount = field("Сумма нового поступления, ₽");
            VBox paymentHistory = new VBox(4);
            Runnable reloadPayments = () -> runAsync(() -> api.getObject("/api/orders/" + selectedOrderId + "/payments"), result -> {
                paymentInfo.setText("Стоимость: " + money(result.get("agreedPrice")) + " ₽ · Получено: " +
                    money(result.get("paidAmount")) + " ₽ · Остаток: " + money(result.get("balance")) + " ₽");
                paymentHistory.getChildren().clear();
                List<Map<String,Object>> rows = (List<Map<String,Object>>) result.get("payments");
                if (rows.isEmpty()) paymentHistory.getChildren().add(new Label("Поступлений пока нет."));
                else for (Map<String,Object> row : rows)
                    paymentHistory.getChildren().add(new Label(money(row.get("amount")) + " ₽ · " + row.get("paidAt")));
            }, paymentInfo);
            Button addPayment = new Button("Зафиксировать оплату");
            addPayment.setOnAction(e -> {
                try {
                    BigDecimal amount = new BigDecimal(paymentAmount.getText().trim().replace(',', '.'));
                    if (amount.compareTo(BigDecimal.ZERO) <= 0) { paymentInfo.setText("Сумма должна быть больше нуля."); return; }
                    runAsync(() -> api.post("/api/orders/" + selectedOrderId + "/payments", Map.of("amount", amount)), result -> {
                        paymentAmount.clear(); paymentInfo.setText("Оплата сохранена."); reloadPayments.run();
                    }, paymentInfo);
                } catch (NumberFormatException ex) {
                    paymentInfo.setText("Введите сумму числом, например 500 или 1250.50.");
                }
            });
            reloadPayments.run();
            controls.getChildren().addAll(paymentHeading, paymentInfo, paymentAmount, addPayment,
                new Label("История поступлений"), paymentHistory);

            ComboBox<String> newStatus=new ComboBox<>();
            newStatus.getItems().addAll("ACCEPTED","IN_PROGRESS","WAITING_FOR_CLIENT","COMPLETED","CANCELLED");
            newStatus.setValue("ACCEPTED");
            Button update=new Button("Изменить статус");
            update.setOnAction(e -> runAsync(() -> api.patch("/api/orders/"+selectedOrderId+"/status",
                Map.of("status",newStatus.getValue())),r->{status.setText("Статус обновлён."); refreshNotificationCount(notificationsButton);},status));
            DatePicker dueDate = new DatePicker();
            dueDate.setPromptText("Планируемая дата сдачи");
            if (order.get("dueDate") != null) dueDate.setValue(java.time.LocalDate.parse(String.valueOf(order.get("dueDate"))));
            ComboBox<Integer> priority = new ComboBox<>();
            priority.getItems().addAll(1,2,3,4,5);
            priority.setValue(order.get("priority") == null ? 3 : ((Number)order.get("priority")).intValue());
            Button savePlanning = new Button("Сохранить план");
            savePlanning.setOnAction(ev -> runAsync(() -> {
                Map<String,Object> planning = new LinkedHashMap<>();
                planning.put("dueDate", dueDate.getValue() == null ? null : dueDate.getValue().toString());
                planning.put("priority", priority.getValue());
                return api.patch("/api/orders/"+selectedOrderId+"/planning", planning);
            }, saved -> {
                selectedOrder = saved;
                status.setText("Срок и приоритет сохранены.");
                data.setText("Клиент: "+saved.get("clientName")+"\nТип: "+saved.get("orderType")+
                    "\nФон: "+saved.get("backgroundType")+"\nСтоимость: "+(saved.get("agreedPrice")==null?"не указана":saved.get("agreedPrice")+" ₽")+
                    "\nСтатус: "+saved.get("status")+"\nПриоритет: "+saved.getOrDefault("priority",3)+"/5"+
                    "\nСрок: "+(saved.get("dueDate")==null?"не установлен":saved.get("dueDate"))+
                    "\nОписание: "+saved.get("description")+"\nПерсонаж: "+saved.get("characterDetails"));
                cachedOrders.replaceAll(o -> ((Number)o.get("id")).longValue()==selectedOrderId ? saved : o);
            }, status));
            controls.getChildren().addAll(newStatus,update,new Label("Планирование"),new Label("Срок выполнения"),dueDate,
                new Label("Приоритет (1 — обычный, 5 — самый высокий)"),priority,savePlanning);
        }

        if ("CLIENT".equals(currentUser.get("role")) && "COMPLETED".equals(String.valueOf(order.get("status")))) {
            Label reviewHeading = new Label("Отзыв о художнике");
            reviewHeading.setStyle("-fx-font-weight:bold;");
            Label reviewFeedback = new Label("Проверяем, оставлен ли отзыв...");
            ComboBox<Integer> rating = new ComboBox<>();
            rating.getItems().addAll(5,4,3,2,1); rating.setValue(5);
            TextArea reviewComment = new TextArea(); reviewComment.setPromptText("Расскажите о своём опыте (необязательно)"); reviewComment.setPrefRowCount(3);
            Button submitReview = new Button("Опубликовать отзыв");
            submitReview.setOnAction(ev -> runAsync(() -> api.post("/api/orders/" + selectedOrderId + "/review",
                Map.of("rating", rating.getValue(), "comment", reviewComment.getText().trim())),
                saved -> { reviewFeedback.setText("Спасибо! Ваш отзыв опубликован."); submitReview.setDisable(true); rating.setDisable(true); reviewComment.setDisable(true); },
                reviewFeedback));
            runAsync(() -> api.getObject("/api/orders/" + selectedOrderId + "/review"), existing -> {
                if (Boolean.TRUE.equals(existing.get("reviewed"))) {
                    reviewFeedback.setText("Вы уже оценили художника: " + existing.get("rating") + "/5" +
                        (existing.get("comment") == null || String.valueOf(existing.get("comment")).isBlank() ? "" : "\\n" + existing.get("comment")));
                    rating.setDisable(true); reviewComment.setDisable(true); submitReview.setDisable(true);
                } else {
                    reviewFeedback.setText("Вы можете оставить один отзыв об этом завершённом заказе.");
                }
            }, reviewFeedback);
            controls.getChildren().addAll(reviewHeading, rating, reviewComment, submitReview, reviewFeedback);
        }

        Label chatHeading=new Label("Переписка");
        chatHeading.setStyle("-fx-font-size:16px;-fx-font-weight:bold;-fx-text-fill:#e4dbe0;");
        Label chatHint=new Label("Ваши сообщения справа, собеседника — слева.");
        chatHint.setStyle("-fx-text-fill:#81747b;-fx-font-size:10px;");
        details.getChildren().setAll(title,orderMeta,data,chatHeading,chatHint,messageScroll,messageType,messageText,send,
            attach,refreshRefs,refsBox,new Label("Файлы переписки"),addAttachment,refreshAttachments,attachmentsBox,
            history,historyBox,controls,status);
        loadMessages(selectedOrderId,box); loadReferences(selectedOrderId,refsBox);
        loadAttachments(selectedOrderId,attachmentsBox);
    }



    private void showArtists(ListView<Map<String,Object>> ordersList, VBox details) {
        Label heading = new Label("Художники");
        heading.setStyle("-fx-font-size:22px;-fx-font-weight:bold;-fx-text-fill:#563d52;");
        ListView<Map<String,Object>> artists = new ListView<>();
        artists.setPrefHeight(260);
        artists.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(Map<String,Object> item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) setText(null);
                else setText(String.valueOf(item.get("displayName")) + " · " +
                    (((Number)item.getOrDefault("reviewCount", 0)).longValue() == 0 ? "пока без отзывов" :
                        String.format(Locale.ROOT, "%.1f ★ · %s отзывов",
                            ((Number)item.get("averageRating")).doubleValue(), item.get("reviewCount"))) +
                    (item.get("bio") == null ? "" : "\\n" + item.get("bio")));
            }
        });
        VBox profile = new VBox(9);
        Label feedback = new Label();
        Button refresh = new Button("Обновить список");
        Button open = new Button("Открыть профиль");
        Runnable reload = () -> runAsync(
            () -> mapper.readValue(api.get("/api/artists"), new TypeReference<List<Map<String,Object>>>(){}),
            rows -> artists.getItems().setAll(rows), feedback);
        open.setOnAction(e -> {
            Map<String,Object> selected = artists.getSelectionModel().getSelectedItem();
            if (selected == null) { feedback.setText("Сначала выберите художника."); return; }
            Long id = ((Number) selected.get("id")).longValue();
            runAsync(() -> api.getObject("/api/artists/" + id), data -> {
                Label name = new Label(String.valueOf(data.get("displayName")));
                name.setStyle("-fx-font-size:20px;-fx-font-weight:bold;-fx-text-fill:#563d52;");
                Label bio = new Label(data.get("bio") == null ? "Художник пока не добавил описание." : String.valueOf(data.get("bio")));
                bio.setWrapText(true);
                Label contact = new Label(data.get("contactInfo") == null ? "" : "Контакты: " + data.get("contactInfo"));
                Label taglineView = new Label(Objects.toString(data.get("tagline"), ""));
                taglineView.setStyle("-fx-font-size:15px;-fx-text-fill:#b49aa5;");
                Label specializationView = new Label(data.get("specialization") == null ? "" : "Направление: " + data.get("specialization"));
                String accentColor = Objects.toString(data.get("accentColor"), "#482b36");
                name.setStyle("-fx-font-size:24px;-fx-font-weight:bold;-fx-text-fill:" + accentColor + ";");
                ImageView coverView = new ImageView();
                coverView.setFitWidth(720); coverView.setFitHeight(170);
                coverView.setPreserveRatio(true); coverView.setSmooth(true);
                StackPane coverFrame = new StackPane(coverView);
                coverFrame.setMinHeight(145);
                coverFrame.setMaxWidth(Double.MAX_VALUE);
                coverFrame.setStyle("-fx-background-color:#211b21;-fx-background-radius:10;-fx-border-color:" + accentColor + ";-fx-border-radius:10;");
                Label ratingSummary = new Label("Рейтинг: " + (((Number)data.getOrDefault("reviewCount",0)).longValue()==0
                    ? "пока нет отзывов" : String.format(Locale.ROOT, "%.1f / 5 · %s отзывов",
                        ((Number)data.get("averageRating")).doubleValue(), data.get("reviewCount"))));
                VBox reviewList = new VBox(5);
                runAsync(() -> mapper.readValue(api.get("/api/artists/" + id + "/reviews"),
                    new TypeReference<List<Map<String,Object>>>(){}), rows -> {
                    reviewList.getChildren().clear();
                    if (rows.isEmpty()) reviewList.getChildren().add(new Label("Отзывов пока нет."));
                    else for (Map<String,Object> review : rows) {
                        Label row = new Label("★ " + review.get("rating") + "/5 · " + review.get("clientName") +
                            " · " + review.get("orderTitle") + (review.get("comment") == null || String.valueOf(review.get("comment")).isBlank()
                                ? "" : "\\n" + review.get("comment")));
                        row.setWrapText(true); reviewList.getChildren().add(row);
                    }
                }, feedback);
                List<Map<String,Object>> gallery = (List<Map<String,Object>>) data.get("gallery");
                List<Map<String,Object>> safeGallery = gallery == null ? List.of() : gallery;
                TilePane portfolioGrid = new TilePane();
                portfolioGrid.setHgap(14);
                portfolioGrid.setVgap(14);
                portfolioGrid.setPrefColumns(3);
                portfolioGrid.setPrefTileWidth(205);
                TextField portfolioSearch = field("Найти работу по названию");
                ComboBox<String> portfolioCategory = new ComboBox<>();
                portfolioCategory.getItems().addAll("Все категории", "Персонажи", "Портреты", "Фэнтези", "Чиби", "Фоны", "Другое");
                portfolioCategory.setValue("Все категории");
                Label portfolioCount = new Label();
                portfolioCount.setStyle("-fx-text-fill:#a994a0;");
                List<VBox> portfolioCards = new ArrayList<>();
                Runnable filterPortfolio = () -> {
                    String query = portfolioSearch.getText() == null ? "" : portfolioSearch.getText().trim().toLowerCase(Locale.ROOT);
                    String selectedCategory = portfolioCategory.getValue();
                    List<VBox> visibleCards = new ArrayList<>();
                    for (int index = 0; index < portfolioCards.size(); index++) {
                        Map<String,Object> work = safeGallery.get(index);
                        String titleText = Objects.toString(work.get("title"), "");
                        String categoryText = Objects.toString(work.get("category"), "");
                        boolean matchesCategory = selectedCategory == null || "Все категории".equals(selectedCategory)
                            || selectedCategory.equals(categoryText);
                        boolean matchesQuery = query.isEmpty() || titleText.toLowerCase(Locale.ROOT).contains(query)
                            || Objects.toString(work.get("description"), "").toLowerCase(Locale.ROOT).contains(query);
                        if (matchesCategory && matchesQuery) visibleCards.add(portfolioCards.get(index));
                    }
                    portfolioGrid.getChildren().setAll(visibleCards);
                    portfolioCount.setText("Показано " + visibleCards.size() + " из " + safeGallery.size() + " работ");
                    if (visibleCards.isEmpty()) portfolioGrid.getChildren().add(new Label(
                        safeGallery.isEmpty() ? "Художник пока не опубликовал работы." : "По этому фильтру работ не найдено."));
                };
                for (Map<String,Object> work : safeGallery) {
                    Long workId = ((Number) work.get("id")).longValue();
                    String filename = String.valueOf(work.get("filename"));
                    ImageView thumbnail = new ImageView();
                    thumbnail.setFitWidth(183);
                    thumbnail.setFitHeight(150);
                    thumbnail.setPreserveRatio(true);
                    thumbnail.setSmooth(true);
                    StackPane imageFrame = new StackPane(thumbnail, new Label("Загрузка…"));
                    imageFrame.setMinHeight(154);
                    imageFrame.setStyle("-fx-background-color:#211b21;-fx-background-radius:10;");
                    Label workTitle = new Label(String.valueOf(work.get("title")));
                    workTitle.setWrapText(true);
                    workTitle.setStyle("-fx-font-size:13px;-fx-font-weight:bold;-fx-text-fill:#e0d6da;");
                    String categoryText = Objects.toString(work.get("category"), "Без категории");
                    Label categoryChip = new Label(categoryText);
                    categoryChip.setStyle("-fx-background-color:#35212a;-fx-text-fill:#d8cfd2;-fx-background-radius:12;-fx-padding:4 9 4 9;-fx-font-size:10px;");
                    Label featuredChip = new Label(Boolean.TRUE.equals(work.get("featured")) ? "★ ИЗБРАННОЕ" : "");
                    featuredChip.setStyle("-fx-text-fill:#c4a6b2;-fx-font-size:10px;-fx-font-weight:bold;");
                    HBox cardMeta = new HBox(7, categoryChip, featuredChip);
                    Label workDescription = new Label(work.get("description") == null ? "" : String.valueOf(work.get("description")));
                    workDescription.setWrapText(true);
                    workDescription.setMaxHeight(42);
                    workDescription.setStyle("-fx-text-fill:#a994a0;-fx-font-size:11px;");
                    Button saveWork = new Button("♡ Сохранить работу");
                    saveWork.setOnAction(ev -> runAsync(
                        () -> api.post("/api/favorites/artworks/" + workId, Map.of()),
                        saved -> { saveWork.setText("♥ Сохранено"); saveWork.setDisable(true); feedback.setText("Работа добавлена в сохранённые."); },
                        feedback));
                    saveWork.setOnMouseClicked(ev -> ev.consume());
                    VBox workCard = new VBox(8, imageFrame, cardMeta, workTitle, workDescription, saveWork);
                    workCard.setPadding(new Insets(10));
                    workCard.setPrefWidth(205);
                    workCard.setStyle("-fx-background-color:#1d191e;-fx-background-radius:13;-fx-border-color:#40313a;-fx-border-radius:13;-fx-cursor:hand;");
                    workCard.setOnMouseClicked(ev -> runAsync(
                        () -> api.getBytes("/api/artists/" + id + "/gallery/" + workId + "/file"),
                        bytes -> showReferencePreview(filename, bytes), feedback));
                    portfolioCards.add(workCard);
                    runAsync(() -> api.getBytes("/api/artists/" + id + "/gallery/" + workId + "/file"),
                        bytes -> {
                            Image image = new Image(new ByteArrayInputStream(bytes), 183, 150, true, true);
                            if (!image.isError()) {
                                thumbnail.setImage(image);
                                imageFrame.getChildren().setAll(thumbnail);
                            } else imageFrame.getChildren().setAll(new Label("Не удалось загрузить"));
                        }, feedback);
                }
                portfolioSearch.textProperty().addListener((o, old, value) -> filterPortfolio.run());
                portfolioCategory.setOnAction(ev -> filterPortfolio.run());
                filterPortfolio.run();
                Button saveArtist = new Button("♥ Добавить в избранные художники");
                saveArtist.setOnAction(ev -> runAsync(
                    () -> api.post("/api/favorites/artists/" + id, Map.of()),
                    saved -> { saveArtist.setText("♥ Художник в избранном"); saveArtist.setDisable(true); feedback.setText("Художник добавлен в избранное."); },
                    feedback));
                Button orderFromArtist = new Button("Заказать у этого художника");
                orderFromArtist.setOnAction(ev -> showCreateOrder(ordersList, details, id));
                Button artistFaq = new Button("Частые вопросы этого художника");
                artistFaq.setOnAction(ev -> showFaq(details, id, false));
                Label portfolioHeading = new Label("Портфолио");
                portfolioHeading.setStyle("-fx-font-size:19px;-fx-font-weight:bold;-fx-text-fill:#e0d6da;");
                VBox portfolioControls = new VBox(7, new HBox(9, portfolioSearch, portfolioCategory), portfolioCount);
                profile.getChildren().setAll(coverFrame, name, taglineView, specializationView, bio, contact, ratingSummary, saveArtist, orderFromArtist,
                    new Separator(), new Label("Отзывы клиентов"), reviewList,
                    new Separator(), portfolioHeading, portfolioControls, portfolioGrid, artistFaq);
                if (Boolean.TRUE.equals(data.get("coverAvailable"))) {
                    runAsync(() -> api.getBytes("/api/artists/" + id + "/cover"),
                        bytes -> {
                            Image image = new Image(new ByteArrayInputStream(bytes), 720, 170, true, true);
                            if (!image.isError()) coverView.setImage(image);
                        }, feedback);
                }
                if (Boolean.TRUE.equals(data.get("avatarAvailable"))) {
                    runAsync(() -> api.getBytes("/api/artists/" + id + "/avatar"),
                        bytes -> {
                            Image image = new Image(new ByteArrayInputStream(bytes));
                            ImageView avatar = new ImageView(image);
                            avatar.setFitWidth(92); avatar.setFitHeight(92); avatar.setPreserveRatio(true);
                            profile.getChildren().add(1, avatar);
                        }, feedback);
                }
            }, feedback);
        });
        refresh.setOnAction(e -> reload.run());
        details.getChildren().setAll(heading, artists, new HBox(8, refresh, open), profile, feedback);
        reload.run();
    }


    private void showOrderHistory(VBox details) {
        Label heading = new Label("История заказов");
        heading.setStyle("-fx-font-size:22px;-fx-font-weight:bold;");
        Label summary = new Label("Завершённые и отменённые заказы");
        ListView<Map<String,Object>> items = new ListView<>();
        items.setPrefHeight(390);
        items.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(Map<String,Object> item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) setText(null);
                else setText("#" + item.get("id") + " · " + item.get("title") +
                    "\\nХудожник: " + Objects.toString(item.get("artistName"), "Не назначен") +
                    " · " + item.get("status") + "\\nСоздан: " + item.get("createdAt"));
            }
        });
        Label feedback = new Label();
        Button refresh = new Button("Обновить историю");
        Button open = new Button("Открыть заказ");
        Runnable reload = () -> runAsync(
            () -> mapper.readValue(api.get("/api/orders"), new TypeReference<List<Map<String,Object>>>(){}),
            rows -> {
                cachedOrders = new ArrayList<>(rows);
                List<Map<String,Object>> closed = rows.stream()
                    .filter(o -> "COMPLETED".equals(String.valueOf(o.get("status"))) ||
                        "CANCELLED".equals(String.valueOf(o.get("status")))).toList();
                items.getItems().setAll(closed);
                feedback.setText(closed.isEmpty() ? "Завершённых или отменённых заказов пока нет." :
                    "В истории заказов: " + closed.size());
            }, feedback);
        refresh.setOnAction(e -> reload.run());
        open.setOnAction(e -> {
            Map<String,Object> selected = items.getSelectionModel().getSelectedItem();
            if (selected == null) { feedback.setText("Выберите заказ из истории."); return; }
            showOrder(selected, details);
        });
        details.getChildren().setAll(heading, summary, items, new HBox(8,refresh,open), feedback);
        reload.run();
    }

    private void showFavoriteArtists(VBox details, ListView<Map<String,Object>> ordersList) {
        Label heading = new Label("Избранные художники");
        heading.setStyle("-fx-font-size:22px;-fx-font-weight:bold;");
        ListView<Map<String,Object>> items = new ListView<>();
        items.setPrefHeight(360);
        items.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(Map<String,Object> item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) setText(null);
                else setText(item.get("displayName") + " · " +
                    (((Number)item.getOrDefault("reviewCount",0)).longValue() == 0 ? "Без отзывов" :
                        String.format(Locale.ROOT, "%.1f ★ · %s отзывов",
                            ((Number)item.get("averageRating")).doubleValue(), item.get("reviewCount"))) +
                    (item.get("specialization") == null ? "" : "\\n" + item.get("specialization")) +
                    (item.get("bio") == null ? "" : "\\n" + item.get("bio")));
            }
        });
        Label feedback = new Label();
        Button refresh = new Button("Обновить");
        Button order = new Button("Заказать у выбранного художника");
        Button remove = new Button("Убрать из избранного");
        Runnable reload = () -> runAsync(
            () -> mapper.readValue(api.get("/api/favorites/artists"), new TypeReference<List<Map<String,Object>>>(){}),
            rows -> { items.getItems().setAll(rows); feedback.setText(rows.isEmpty() ? "Пока нет избранных художников." : "Сохранено художников: " + rows.size()); },
            feedback);
        refresh.setOnAction(e -> reload.run());
        remove.setOnAction(e -> {
            Map<String,Object> selected = items.getSelectionModel().getSelectedItem();
            if (selected == null) { feedback.setText("Выберите художника."); return; }
            Long id = ((Number)selected.get("id")).longValue();
            runAsync(() -> { api.delete("/api/favorites/artists/" + id); return true; },
                result -> { feedback.setText("Художник удалён из избранного."); reload.run(); }, feedback);
        });
        order.setOnAction(e -> {
            Map<String,Object> selected = items.getSelectionModel().getSelectedItem();
            if (selected == null) { feedback.setText("Выберите художника."); return; }
            showCreateOrder(ordersList, details, ((Number)selected.get("id")).longValue());
        });
        details.getChildren().setAll(heading, items, new HBox(8,refresh,order,remove), feedback);
        reload.run();
    }

    private void showSavedArtworks(VBox details) {
        Label heading = new Label("Сохранённые работы");
        heading.setStyle("-fx-font-size:22px;-fx-font-weight:bold;");
        ListView<Map<String,Object>> items = new ListView<>();
        items.setPrefHeight(360);
        items.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(Map<String,Object> item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) setText(null);
                else setText(item.get("title") + " · " + item.get("artistName") +
                    (item.get("category") == null ? "" : " · " + item.get("category")) +
                    (item.get("description") == null ? "" : "\\n" + item.get("description")));
            }
        });
        Label feedback = new Label();
        Button refresh = new Button("Обновить");
        Button open = new Button("Открыть работу");
        Button remove = new Button("Убрать из сохранённых");
        Runnable reload = () -> runAsync(
            () -> mapper.readValue(api.get("/api/favorites/artworks"), new TypeReference<List<Map<String,Object>>>(){}),
            rows -> { items.getItems().setAll(rows); feedback.setText(rows.isEmpty() ? "Пока нет сохранённых работ." : "Сохранено работ: " + rows.size()); },
            feedback);
        refresh.setOnAction(e -> reload.run());
        open.setOnAction(e -> {
            Map<String,Object> selected = items.getSelectionModel().getSelectedItem();
            if (selected == null) { feedback.setText("Выберите работу."); return; }
            Long artistId = ((Number)selected.get("artistId")).longValue();
            Long artworkId = ((Number)selected.get("artworkId")).longValue();
            String filename = Objects.toString(selected.get("filename"), "Работа");
            runAsync(() -> api.getBytes("/api/artists/" + artistId + "/gallery/" + artworkId + "/file"),
                bytes -> showReferencePreview(filename, bytes), feedback);
        });
        remove.setOnAction(e -> {
            Map<String,Object> selected = items.getSelectionModel().getSelectedItem();
            if (selected == null) { feedback.setText("Выберите работу."); return; }
            Long id = ((Number)selected.get("artworkId")).longValue();
            runAsync(() -> { api.delete("/api/favorites/artworks/" + id); return true; },
                result -> { feedback.setText("Работа удалена из сохранённых."); reload.run(); }, feedback);
        });
        details.getChildren().setAll(heading, items, new HBox(8,refresh,open,remove), feedback);
        reload.run();
    }

    private void showFaq(VBox details, Long artistId, boolean manage) {
        Label heading = new Label(manage ? "FAQ и центр помощи" : "Частые вопросы художника");
        heading.setStyle("-fx-font-size:22px;-fx-font-weight:bold;");
        TextField search = field("Поиск по вопросам и ответам");
        ComboBox<String> category = new ComboBox<>();
        category.getItems().addAll("Все категории", "Заказ", "Оплата", "Сроки", "Правки", "Файлы", "Общее");
        category.setValue("Все категории");
        ListView<Map<String,Object>> items = new ListView<>();
        items.setPrefHeight(300);
        items.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(Map<String,Object> item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) setText(null);
                else setText("[" + item.get("category") + "] " + item.get("question") + "\\n" + item.get("answer"));
            }
        });
        Label feedback = new Label();
        TextField question = field("Вопрос");
        TextArea answer = new TextArea(); answer.setPromptText("Подробный ответ"); answer.setPrefRowCount(4);
        ComboBox<String> editCategory = new ComboBox<>();
        editCategory.getItems().addAll("Заказ", "Оплата", "Сроки", "Правки", "Файлы", "Общее");
        editCategory.setValue("Общее");
        TextField sort = field("Порядок отображения (0, 1, 2...)"); sort.setText("0");
        CheckBox active = new CheckBox("Показывать клиентам"); active.setSelected(true);
        Button save = new Button("Добавить вопрос");
        Button update = new Button("Сохранить изменения");
        Button remove = new Button("Удалить выбранный");
        Button clear = new Button("Очистить форму");
        final Long[] editingId = {null};
        List<Map<String,Object>> all = new ArrayList<>();
        Runnable filter = () -> {
            String q = search.getText() == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
            String cat = category.getValue();
            List<Map<String,Object>> visible = all.stream().filter(row ->
                ("Все категории".equals(cat) || cat.equals(row.get("category"))) &&
                (q.isEmpty() || String.valueOf(row.get("question")).toLowerCase(Locale.ROOT).contains(q)
                    || String.valueOf(row.get("answer")).toLowerCase(Locale.ROOT).contains(q))).toList();
            items.getItems().setAll(visible);
        };
        Runnable reload = () -> runAsync(() -> mapper.readValue(api.get("/api/faq" +
            (artistId == null ? "" : "?artistId=" + artistId)), new TypeReference<List<Map<String,Object>>>(){}),
            rows -> { all.clear(); all.addAll(rows); filter.run(); }, feedback);
        search.textProperty().addListener((o,old,value) -> filter.run());
        category.setOnAction(e -> filter.run());
        items.getSelectionModel().selectedItemProperty().addListener((o,old,row) -> {
            if (row == null || !manage) return;
            editingId[0] = ((Number)row.get("id")).longValue();
            question.setText(String.valueOf(row.get("question")));
            answer.setText(String.valueOf(row.get("answer")));
            editCategory.setValue(String.valueOf(row.get("category")));
            sort.setText(String.valueOf(row.get("sortOrder")));
            active.setSelected(Boolean.TRUE.equals(row.get("active")));
            update.setDisable(false);
        });
        Runnable clearForm = () -> { editingId[0] = null; question.clear(); answer.clear(); editCategory.setValue("Общее"); sort.setText("0"); active.setSelected(true); update.setDisable(true); };
        clear.setOnAction(e -> clearForm.run());
        java.util.function.Supplier<Map<String,Object>> payload = () -> {
            Map<String,Object> body = new LinkedHashMap<>();
            body.put("question", question.getText().trim()); body.put("answer", answer.getText().trim());
            body.put("category", editCategory.getValue()); body.put("sortOrder", Integer.parseInt(sort.getText().trim()));
            body.put("active", active.isSelected()); return body;
        };
        save.setOnAction(e -> {
            if (question.getText().isBlank() || answer.getText().isBlank()) { feedback.setText("Заполните вопрос и ответ."); return; }
            runAsync(() -> { api.post("/api/faq", payload.get()); return true; },
                ok -> { feedback.setText("Вопрос добавлен."); clearForm.run(); reload.run(); }, feedback);
        });
        update.setDisable(true);
        update.setOnAction(e -> {
            if (editingId[0] == null) return;
            runAsync(() -> { api.put("/api/faq/" + editingId[0], payload.get()); return true; },
                ok -> { feedback.setText("Изменения сохранены."); clearForm.run(); reload.run(); }, feedback);
        });
        remove.setOnAction(e -> {
            if (editingId[0] == null) { feedback.setText("Выберите вопрос для удаления."); return; }
            runAsync(() -> { api.delete("/api/faq/" + editingId[0]); return true; },
                ok -> { feedback.setText("Вопрос удалён."); clearForm.run(); reload.run(); }, feedback);
        });
        VBox content = new VBox(9, heading, search, new Label("Категория"), category, items);
        if (manage) content.getChildren().addAll(new Label("Управление FAQ"), question, answer,
            editCategory, sort, active, new HBox(8, save, update, remove, clear));
        content.getChildren().add(feedback);
        details.getChildren().setAll(content);
        reload.run();
    }

    private void showGallery(VBox details) {
        Label heading = new Label("Галерея работ");
        heading.setStyle("-fx-font-size:22px;-fx-font-weight:bold;-fx-text-fill:#563d52;");
        ListView<Map<String,Object>> items = new ListView<>();
        items.setPrefHeight(300);
        items.setCellFactory(v -> new ListCell<>() {
            private final ImageView thumbnail = new ImageView();
            private final Label title = new Label();
            private final Label subtitle = new Label();
            private final VBox text = new VBox(5, title, subtitle);
            private final HBox row = new HBox(12, thumbnail, text);
            {
                thumbnail.setFitWidth(92); thumbnail.setFitHeight(76);
                thumbnail.setPreserveRatio(true); thumbnail.setSmooth(true);
                row.setAlignment(Pos.CENTER_LEFT); row.setPadding(new Insets(6));
                title.setStyle("-fx-text-fill:#e0d6da;-fx-font-weight:bold;-fx-font-size:14px;");
                subtitle.setStyle("-fx-text-fill:#b49aa5;-fx-font-size:12px;");
                subtitle.setWrapText(true);
            }
            @Override protected void updateItem(Map<String,Object> item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setGraphic(null); setText(null); return; }
                Object idValue = item.get("id");
                long artworkId = idValue instanceof Number ? ((Number) idValue).longValue() : -1;
                title.setText((Boolean.TRUE.equals(item.get("featured")) ? "★ " : "") + item.get("title"));
                subtitle.setText(String.valueOf(item.getOrDefault("artistName", "")) +
                    (item.get("description") == null ? "" : " · " + item.get("description")));
                thumbnail.setImage(null);
                setGraphic(row);
                if (artworkId > 0) {
                    Thread loader = new Thread(() -> {
                        try {
                            byte[] bytes = api.getBytes("/api/gallery/" + artworkId + "/file");
                            Image image = new Image(new ByteArrayInputStream(bytes), 180, 140, true, true);
                            Platform.runLater(() -> {
                                Map<String,Object> current = getItem();
                                Object currentId = current == null ? null : current.get("id");
                                if (currentId instanceof Number && ((Number) currentId).longValue() == artworkId)
                                    thumbnail.setImage(image);
                            });
                        } catch (Exception ignored) { }
                    }, "artmanager-gallery-thumb-" + artworkId);
                    loader.setDaemon(true); loader.start();
                }
            }
        });
        Label feedback = new Label();
        Button refresh = new Button("Обновить галерею");
        Button open = new Button("Открыть работу");
        Button remove = new Button("Удалить мою работу");
        TextField title = field("Название работы");
        TextArea description = new TextArea();
        description.setPromptText("Короткое описание (необязательно)");
        ComboBox<String> workCategory = new ComboBox<>();
        workCategory.getItems().addAll("Персонажи", "Портреты", "Фэнтези", "Чиби", "Фоны", "Другое");
        workCategory.setPromptText("Категория портфолио");
        description.setPrefRowCount(2);
        Button publish = new Button("Опубликовать работу");
        boolean artist = "ARTIST".equals(currentUser.get("role"));
        Runnable reload = () -> runAsync(
            () -> mapper.readValue(api.get("/api/gallery"), new TypeReference<List<Map<String,Object>>>(){}),
            rows -> items.getItems().setAll(rows), feedback);
        CheckBox visibility = new CheckBox("Показывать в публичном портфолио");
        CheckBox featured = new CheckBox("Отметить как избранную работу");
        TextField displayOrder = field("Порядок (0 — сначала)");
        displayOrder.setText("0");
        Runnable applyPresentation = () -> {
            Map<String,Object> selected = items.getSelectionModel().getSelectedItem();
            if (selected == null) { feedback.setText("Сначала выберите свою работу."); return; }
            try {
                int order = Integer.parseInt(displayOrder.getText().trim());
                Map<String,Object> request = new LinkedHashMap<>();
                request.put("publicVisible", visibility.isSelected());
                request.put("featured", featured.isSelected());
                request.put("displayOrder", order);
                request.put("category", workCategory.getValue());
                Long id = ((Number) selected.get("id")).longValue();
                runAsync(() -> api.patch("/api/gallery/" + id + "/presentation", request),
                    result -> { feedback.setText("Настройки портфолио сохранены."); reload.run(); }, feedback);
            } catch (NumberFormatException ex) { feedback.setText("Порядок должен быть целым числом."); }
        };
        items.getSelectionModel().selectedItemProperty().addListener((o,old,selected) -> {
            if (selected == null || !artist) return;
            visibility.setSelected(!Boolean.FALSE.equals(selected.get("publicVisible")));
            featured.setSelected(Boolean.TRUE.equals(selected.get("featured")));
            displayOrder.setText(String.valueOf(selected.getOrDefault("displayOrder", 0)));
            workCategory.setValue(selected.get("category") == null ? null : String.valueOf(selected.get("category")));
        });
        Button toggleVisibility = new Button("Скрыть / показать");
        toggleVisibility.setOnAction(e -> {
            Map<String,Object> selected = items.getSelectionModel().getSelectedItem();
            if (selected == null) { feedback.setText("Сначала выберите работу."); return; }
            visibility.setSelected(!Boolean.FALSE.equals(selected.get("publicVisible")));
            visibility.setSelected(!visibility.isSelected());
            applyPresentation.run();
        });
        Button toggleFeatured = new Button("☆ В избранное");
        toggleFeatured.setOnAction(e -> {
            Map<String,Object> selected = items.getSelectionModel().getSelectedItem();
            if (selected == null) { feedback.setText("Сначала выберите работу."); return; }
            featured.setSelected(!Boolean.TRUE.equals(selected.get("featured")));
            applyPresentation.run();
        });
        Button moveUp = new Button("↑ Выше");
        moveUp.setOnAction(e -> {
            try { displayOrder.setText(String.valueOf(Math.max(0, Integer.parseInt(displayOrder.getText()) - 1))); applyPresentation.run(); }
            catch (NumberFormatException ex) { feedback.setText("Порядок должен быть целым числом."); }
        });
        Button moveDown = new Button("↓ Ниже");
        moveDown.setOnAction(e -> {
            try { displayOrder.setText(String.valueOf(Integer.parseInt(displayOrder.getText()) + 1)); applyPresentation.run(); }
            catch (NumberFormatException ex) { feedback.setText("Порядок должен быть целым числом."); }
        });
        refresh.setOnAction(e -> reload.run());
        open.setOnAction(e -> {
            Map<String,Object> selected = items.getSelectionModel().getSelectedItem();
            if (selected == null) { feedback.setText("Сначала выберите работу."); return; }
            int index = items.getSelectionModel().getSelectedIndex();
            showGalleryArtwork(items.getItems(), index, feedback);
        });
        if (artist) {
            publish.setOnAction(e -> {
                if (title.getText().isBlank()) { feedback.setText("Введите название работы."); return; }
                FileChooser chooser = new FileChooser();
                chooser.setTitle("Выберите готовую работу");
                chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Изображения", "*.png", "*.jpg", "*.jpeg", "*.webp"));
                File file = chooser.showOpenDialog(stage);
                if (file == null) return;
                Map<String,String> fields = new LinkedHashMap<>();
                fields.put("title", title.getText().trim());
                fields.put("description", description.getText().trim());
                if (workCategory.getValue() != null) fields.put("category", workCategory.getValue());
                runAsync(() -> { api.upload("/api/gallery", file.toPath(), fields); return true; },
                    result -> { title.clear(); description.clear(); workCategory.setValue(null); feedback.setText("Работа опубликована."); reload.run(); },
                    feedback);
            });
            remove.setOnAction(e -> {
                Map<String,Object> selected = items.getSelectionModel().getSelectedItem();
                if (selected == null) { feedback.setText("Выберите свою работу."); return; }
                Long id = ((Number) selected.get("id")).longValue();
                runAsync(() -> { api.delete("/api/gallery/" + id); return true; },
                    result -> { feedback.setText("Работа удалена."); reload.run(); }, feedback);
            });
        }
        VBox content = new VBox(10, heading, items, new HBox(8, refresh, open));
        if (artist) content.getChildren().addAll(new Label("Добавить работу в портфолио"), title, description, workCategory, publish,
            new Separator(), new Label("Настройки выбранной работы"), visibility, featured, workCategory, displayOrder,
            new HBox(8, toggleVisibility, toggleFeatured), new HBox(8, moveUp, moveDown), remove);
        content.getChildren().add(feedback);
        details.getChildren().setAll(content);
        reload.run();
    }


    private void showGalleryArtwork(List<Map<String,Object>> artworks, int startIndex, Label feedback) {
        if (startIndex < 0 || startIndex >= artworks.size()) return;
        Stage viewer = new Stage();
        viewer.initOwner(stage);
        ImageView artworkImage = new ImageView();
        artworkImage.setPreserveRatio(true);
        artworkImage.setSmooth(true);
        artworkImage.setFitWidth(1050);
        artworkImage.setFitHeight(650);
        Label title = new Label();
        title.setStyle("-fx-font-size:20px;-fx-font-weight:bold;-fx-text-fill:#e0d6da;");
        Label metadata = new Label();
        metadata.setWrapText(true);
        metadata.setStyle("-fx-text-fill:#b49aa5;-fx-font-size:13px;");
        Button previous = new Button("← Предыдущая");
        Button next = new Button("Следующая →");
        HBox navigation = new HBox(12, previous, next);
        navigation.setAlignment(Pos.CENTER);
        VBox content = new VBox(12, title, artworkImage, metadata, navigation);
        content.setPadding(new Insets(18));
        content.setAlignment(Pos.CENTER);
        content.setStyle("-fx-background-color:#121013;");
        Scene scene = new Scene(content, 1120, 820);
        applyTheme(scene);
        viewer.setScene(scene);
        Runnable[] show = new Runnable[1];
        final int[] current = {startIndex};
        show[0] = () -> {
            int index = current[0];
            Map<String,Object> work = artworks.get(index);
            long id = ((Number)work.get("id")).longValue();
            title.setText(String.valueOf(work.getOrDefault("title", "Без названия")));
            StringBuilder description = new StringBuilder();
            Object category = work.get("category");
            if (category != null && !String.valueOf(category).isBlank()) description.append("Категория: ").append(category);
            Object text = work.get("description");
            if (text != null && !String.valueOf(text).isBlank()) {
                if (description.length() > 0) description.append("\\n");
                description.append(text);
            }
            if (Boolean.TRUE.equals(work.get("featured"))) {
                if (description.length() > 0) description.append("\\n");
                description.append("★ Избранная работа");
            }
            if (work.get("artistName") != null) {
                if (description.length() > 0) description.append("\\n");
                description.append("Художник: ").append(work.get("artistName"));
            }
            metadata.setText(description + "\\nРабота " + (index + 1) + " из " + artworks.size());
            previous.setDisable(index == 0);
            next.setDisable(index == artworks.size() - 1);
            artworkImage.setImage(null);
            feedback.setText("Загружаем изображение…");
            runAsync(() -> api.getBytes("/api/gallery/" + id + "/file"), bytes -> {
                Image image = new Image(new ByteArrayInputStream(bytes));
                if (image.isError()) {
                    feedback.setText("Не удалось открыть изображение.");
                } else {
                    artworkImage.setImage(image);
                    feedback.setText("");
                }
            }, feedback);
        };
        previous.setOnAction(e -> { if (current[0] > 0) { current[0]--; show[0].run(); } });
        next.setOnAction(e -> { if (current[0] < artworks.size() - 1) { current[0]++; show[0].run(); } });
        viewer.setTitle("Портфолио — просмотр работы");
        viewer.show();
        show[0].run();
    }

    private void showRegularClientManager(VBox details) {
        Label heading=new Label("Постоянные клиенты");heading.setStyle("-fx-font-size:22px;-fx-font-weight:bold;");
        ListView<Map<String,Object>> items=new ListView<>();items.setPrefHeight(230);
        items.setCellFactory(v->new ListCell<>(){@Override protected void updateItem(Map<String,Object> p,boolean empty){super.updateItem(p,empty);setText(empty||p==null?null:p.get("displayName")+" · "+p.get("email")+" · скидка "+p.get("discountPercent")+"%"+(Boolean.TRUE.equals(p.get("discountAvailable"))?" · действует":" · не действует"));}});
        ComboBox<Map<String,Object>> customer=new ComboBox<>();customer.setPromptText("Клиент из списка заказов");
        customer.setCellFactory(v->new ListCell<>(){@Override protected void updateItem(Map<String,Object> p,boolean empty){super.updateItem(p,empty);setText(empty||p==null?null:p.get("displayName")+" · "+p.get("email")+" · заказов: "+p.get("orderCount"));}});
        customer.setButtonCell(new ListCell<>(){@Override protected void updateItem(Map<String,Object> p,boolean empty){super.updateItem(p,empty);setText(empty||p==null?"Выберите клиента":p.get("displayName")+" · "+p.get("email"));}});
        TextField percent=field("Персональная скидка (0–90%)"),starts=field("Начало: ГГГГ-ММ-ДД (необязательно)"),ends=field("Окончание: ГГГГ-ММ-ДД (необязательно)");
        Label feedback=new Label();final Long[] editing={null};final Long[] clientId={null};
        Runnable reset=()->{editing[0]=null;clientId[0]=null;items.getSelectionModel().clearSelection();customer.getSelectionModel().clearSelection();percent.clear();starts.clear();ends.clear();};
        Runnable refresh=()->runAsync(()->mapper.readValue(api.get("/api/artist-clients"),new TypeReference<List<Map<String,Object>>>(){}),rows->items.getItems().setAll(rows),feedback);
        runAsync(()->mapper.readValue(api.get("/api/artist-clients/eligible"),new TypeReference<List<Map<String,Object>>>(){}),rows->{customer.getItems().setAll(rows.stream().filter(r->!Boolean.TRUE.equals(r.get("alreadyAdded"))).toList());},feedback);
        items.getSelectionModel().selectedItemProperty().addListener((o,old,p)->{if(p==null)return;editing[0]=((Number)p.get("id")).longValue();clientId[0]=((Number)p.get("clientId")).longValue();percent.setText(String.valueOf(p.get("discountPercent")));starts.setText(p.get("startsAt")==null?"":String.valueOf(p.get("startsAt")));ends.setText(p.get("endsAt")==null?"":String.valueOf(p.get("endsAt")));customer.getSelectionModel().clearSelection();});
        Button save=new Button("Сохранить клиента и скидку"),remove=new Button("Убрать из списка"),clear=new Button("Очистить"),reload=new Button("Обновить");
        save.setOnAction(e->{try{Map<String,Object> selected=customer.getValue();Long id=clientId[0]!=null?clientId[0]:(selected==null?null:((Number)selected.get("id")).longValue());if(id==null)throw new IllegalArgumentException("Выберите клиента из списка или выделите существующего.");int value=Integer.parseInt(percent.getText().trim());if(value<0||value>90)throw new IllegalArgumentException("Скидка должна быть от 0 до 90%.");java.time.LocalDate from=starts.getText().isBlank()?null:java.time.LocalDate.parse(starts.getText().trim()),to=ends.getText().isBlank()?null:java.time.LocalDate.parse(ends.getText().trim());if(from!=null&&to!=null&&to.isBefore(from))throw new IllegalArgumentException("Проверьте даты скидки.");Map<String,Object> body=new LinkedHashMap<>();body.put("clientId",id);body.put("discountPercent",value);body.put("startsAt",from);body.put("endsAt",to);runAsync(()->editing[0]==null?api.post("/api/artist-clients",body):api.put("/api/artist-clients/"+editing[0],body),r->{feedback.setText("Постоянный клиент и скидка сохранены.");reset.run();refresh.run();},feedback);}catch(Exception ex){feedback.setText(ex.getMessage()==null?"Проверьте введённые данные.":ex.getMessage());}});
        remove.setOnAction(e->{if(editing[0]==null){feedback.setText("Выберите клиента в списке.");return;}Long id=editing[0];runAsync(()->{api.delete("/api/artist-clients/"+id);return true;},r->{feedback.setText("Клиент убран из списка.");reset.run();refresh.run();},feedback);});
        clear.setOnAction(e->reset.run());reload.setOnAction(e->{refresh.run();runAsync(()->mapper.readValue(api.get("/api/artist-clients/eligible"),new TypeReference<List<Map<String,Object>>>(){}),rows->customer.getItems().setAll(rows.stream().filter(r->!Boolean.TRUE.equals(r.get("alreadyAdded"))).toList()),feedback);});
        details.getChildren().setAll(heading,new Label("Клиенты, которые уже оформляли у вас заказы"),customer,new Label("Список постоянных клиентов"),items,new Label("Размер персональной скидки"),percent,new Label("Период действия"),starts,ends,new HBox(8,save,remove,clear,reload),feedback);
        refresh.run();
    }

    private void showPromoCodeManager(VBox details) {
        Label heading=new Label("Промокоды");heading.setStyle("-fx-font-size:22px;-fx-font-weight:bold;");
        ListView<Map<String,Object>> items=new ListView<>();items.setPrefHeight(220);
        items.setCellFactory(v->new ListCell<>(){@Override protected void updateItem(Map<String,Object> p,boolean empty){super.updateItem(p,empty);setText(empty||p==null?null:p.get("code")+" · −"+p.get("discountPercent")+"% · использован "+p.get("usedCount")+"/"+(p.get("maxUses")==null?"∞":p.get("maxUses"))+(Boolean.TRUE.equals(p.get("available"))?" · действует":" · не действует"));}});
        TextField code=field("Код (например ART15)");TextField percent=field("Скидка в процентах (1–90)");
        TextField starts=field("Начало действия: ГГГГ-ММ-ДД");TextField ends=field("Окончание действия: ГГГГ-ММ-ДД");TextField limit=field("Лимит использований (пусто — без лимита)");
        Label feedback=new Label();Button save=new Button("Создать промокод"),remove=new Button("Отключить"),clear=new Button("Очистить");final Long[] editing={null};
        Runnable reset=()->{editing[0]=null;items.getSelectionModel().clearSelection();code.clear();percent.clear();starts.clear();ends.clear();limit.clear();save.setText("Создать промокод");};
        Runnable refresh=()->runAsync(()->mapper.readValue(api.get("/api/coupons"),new TypeReference<List<Map<String,Object>>>(){}),rows->items.getItems().setAll(rows),feedback);
        items.getSelectionModel().selectedItemProperty().addListener((o,old,p)->{if(p==null)return;editing[0]=((Number)p.get("id")).longValue();code.setText(String.valueOf(p.get("code")));percent.setText(String.valueOf(p.get("discountPercent")));starts.setText(p.get("startsAt")==null?"":String.valueOf(p.get("startsAt")));ends.setText(p.get("endsAt")==null?"":String.valueOf(p.get("endsAt")));limit.setText(p.get("maxUses")==null?"":String.valueOf(p.get("maxUses")));save.setText("Сохранить изменения");});
        save.setOnAction(e->{try{String c=code.getText().trim();Integer pc=Integer.valueOf(percent.getText().trim());java.time.LocalDate from=starts.getText().trim().isEmpty()?null:java.time.LocalDate.parse(starts.getText().trim()),to=ends.getText().trim().isEmpty()?null:java.time.LocalDate.parse(ends.getText().trim());Integer max=limit.getText().trim().isEmpty()?null:Integer.valueOf(limit.getText().trim());if(!c.matches("[A-Za-z0-9_-]{3,32}")||pc<1||pc>90||(max!=null&&max<1)||(from!=null&&to!=null&&to.isBefore(from)))throw new IllegalArgumentException("Проверь код, скидку, лимит и даты.");Map<String,Object> body=new LinkedHashMap<>();body.put("code",c);body.put("discountPercent",pc);body.put("startsAt",from);body.put("endsAt",to);body.put("maxUses",max);runAsync(()->editing[0]==null?api.post("/api/coupons",body):api.put("/api/coupons/"+editing[0],body),r->{feedback.setText("Промокод сохранён.");reset.run();refresh.run();},feedback);}catch(Exception ex){feedback.setText(ex.getMessage()==null?"Проверь введённые данные.":ex.getMessage());}});
        remove.setOnAction(e->{if(editing[0]==null){feedback.setText("Выбери промокод в списке.");return;}Long id=editing[0];runAsync(()->{api.delete("/api/coupons/"+id);return true;},r->{feedback.setText("Промокод отключён.");reset.run();refresh.run();},feedback);});
        clear.setOnAction(e->reset.run());
        details.getChildren().setAll(heading,items,new Label("Код"),code,new Label("Размер скидки"),percent,new Label("Период действия"),starts,ends,new Label("Лимит использований"),limit,new Label("Один клиент может применить каждый промокод только один раз. Пустой лимит означает отсутствие ограничения."),new HBox(8,save,remove,clear),feedback);refresh.run();
    }

    private void showPriceManager(VBox details) {
        Label heading=new Label("Прайс-лист");heading.setStyle("-fx-font-size:22px;-fx-font-weight:bold;");
        ListView<Map<String,Object>> items=new ListView<>();items.setPrefHeight(220);
        items.setCellFactory(v->new ListCell<>(){@Override protected void updateItem(Map<String,Object> p,boolean empty){
            super.updateItem(p,empty);setText(empty||p==null?null:p.get("title")+" · "+p.get("price")+" ₽"+(Boolean.TRUE.equals(p.get("discountActive"))?" → "+p.get("effectivePrice")+" ₽ (−"+p.get("discountPercent")+"%)":(p.get("discountPercent")!=null?" · скидка "+p.get("discountPercent")+"%":"")));}});
        TextField title=field("Название услуги");ComboBox<String> type=new ComboBox<>();type.getItems().addAll("SKETCH","LINEART","FULL_COLOR","FULL_ILLUSTRATION");type.setValue("FULL_COLOR");
        ComboBox<String> background=new ComboBox<>();background.getItems().addAll("NONE","DETAILED");background.setValue("NONE");
        TextField price=field("Обычная цена в рублях, например 1500.00");TextField description=field("Описание (необязательно)");
        TextField discount=field("Скидка в процентах (1–90, необязательно)");TextField starts=field("Начало акции: ГГГГ-ММ-ДД");TextField ends=field("Окончание акции: ГГГГ-ММ-ДД");
        Label feedback=new Label();Button save=new Button("Добавить услугу"),remove=new Button("Убрать из прайс-листа"),clear=new Button("Очистить");final Long[] editing={null};
        Runnable reset=()->{editing[0]=null;items.getSelectionModel().clearSelection();title.clear();price.clear();description.clear();discount.clear();starts.clear();ends.clear();type.setValue("FULL_COLOR");background.setValue("NONE");save.setText("Добавить услугу");};
        Runnable refresh=()->runAsync(()->mapper.readValue(api.get("/api/prices"),new TypeReference<List<Map<String,Object>>>(){}),rows->items.getItems().setAll(rows),feedback);
        items.getSelectionModel().selectedItemProperty().addListener((o,old,p)->{if(p==null)return;editing[0]=((Number)p.get("id")).longValue();title.setText(String.valueOf(p.get("title")));type.setValue(String.valueOf(p.get("orderType")));background.setValue(String.valueOf(p.get("backgroundType")));price.setText(String.valueOf(p.get("price")));description.setText(p.get("description")==null?"":String.valueOf(p.get("description")));discount.setText(p.get("discountPercent")==null?"":String.valueOf(p.get("discountPercent")));starts.setText(p.get("discountStartsAt")==null?"":String.valueOf(p.get("discountStartsAt")));ends.setText(p.get("discountEndsAt")==null?"":String.valueOf(p.get("discountEndsAt")));save.setText("Сохранить изменения");});
        save.setOnAction(e->{try{
            BigDecimal amount=new BigDecimal(price.getText().trim().replace(',','.'));if(amount.signum()<=0||amount.scale()>2)throw new NumberFormatException();
            Integer percent=discount.getText().trim().isEmpty()?null:Integer.valueOf(discount.getText().trim());if(percent!=null&&(percent<1||percent>90))throw new IllegalArgumentException("Скидка должна быть от 1 до 90%.");
            java.time.LocalDate startDate=starts.getText().trim().isEmpty()?null:java.time.LocalDate.parse(starts.getText().trim()),endDate=ends.getText().trim().isEmpty()?null:java.time.LocalDate.parse(ends.getText().trim());
            if(percent==null&&(startDate!=null||endDate!=null))throw new IllegalArgumentException("Для дат акции сначала укажите скидку.");
            if(startDate!=null&&endDate!=null&&endDate.isBefore(startDate))throw new IllegalArgumentException("Дата окончания не может быть раньше начала.");
            Map<String,Object> request=new LinkedHashMap<>();request.put("title",title.getText().trim());request.put("orderType",type.getValue());request.put("backgroundType",background.getValue());request.put("price",amount);request.put("description",description.getText().trim());request.put("discountPercent",percent);request.put("discountStartsAt",startDate);request.put("discountEndsAt",endDate);
            runAsync(()->editing[0]==null?api.post("/api/prices",request):api.put("/api/prices/"+editing[0],request),result->{feedback.setText("Прайс-лист и акция сохранены.");reset.run();refresh.run();},feedback);
        }catch(NumberFormatException ex){feedback.setText("Проверь цену, процент и даты в формате ГГГГ-ММ-ДД.");}catch(IllegalArgumentException ex){feedback.setText(ex.getMessage()==null?"Проверь данные акции.":ex.getMessage());}});
        remove.setOnAction(e->{if(editing[0]==null){feedback.setText("Выберите услугу в списке.");return;}Long id=editing[0];runAsync(()->{api.delete("/api/prices/"+id);return true;},r->{feedback.setText("Услуга убрана из прайс-листа.");reset.run();refresh.run();},feedback);});
        clear.setOnAction(e->reset.run());
        details.getChildren().setAll(heading,items,title,new Label("Тип работы"),type,new Label("Фон"),background,price,description,
            new Label("Акция — необязательно"),discount,starts,ends,new Label("Обе даты включаются в период акции. Оставьте процент пустым, чтобы отключить скидку."),
            new HBox(8,save,remove,clear),feedback);refresh.run();
    }

    private void showProfile(VBox details, Label userLabel) {
        Label heading = new Label("Личный кабинет");
        heading.setStyle("-fx-font-size:22px;-fx-font-weight:bold;");
        ImageView avatar = new ImageView();
        avatar.setFitWidth(112);
        avatar.setFitHeight(112);
        avatar.setPreserveRatio(true);
        avatar.setSmooth(true);
        avatar.setVisible(false);
        avatar.setClip(new Circle(56, 56, 56));
        Label avatarFallback = new Label("AM");
        avatarFallback.setStyle("-fx-font-size:28px;-fx-font-weight:bold;-fx-text-fill:#b49aa5;");
        StackPane avatarBox = new StackPane(avatarFallback, avatar);
        avatarBox.setMinSize(112, 112);
        avatarBox.setMaxSize(112, 112);
        TextField displayName = field("Отображаемое имя");
        TextField contactInfo = field("Контакт для связи (например, Telegram)");
        TextArea bio = new TextArea();
        bio.setPromptText("Расскажите о себе и своём стиле рисования...");
        bio.setPrefRowCount(4);
        bio.setWrapText(true);
        Label email = new Label();
        Label role = new Label();
        Label feedback = new Label();
        Button uploadAvatar = new Button("Изменить аватар");
        Button removeAvatar = new Button("Удалить аватар");
        Button saveProfile = new Button("Сохранить профиль");
        PasswordField currentPassword = new PasswordField();
        currentPassword.setPromptText("Текущий пароль");
        PasswordField newPassword = new PasswordField();
        newPassword.setPromptText("Новый пароль (не менее 8 символов)");
        PasswordField repeatPassword = new PasswordField();
        repeatPassword.setPromptText("Повторите новый пароль");
        Button changePassword = new Button("Изменить пароль");
        TextField specialization = field("Специализация: портреты, фэнтези, персонажи...");
        TextField tagline = field("Короткая фраза в шапке профиля");
        ComboBox<String> accent = new ComboBox<>();
        accent.getItems().addAll("#482b36", "#35212a", "#3b3038", "#40343c", "#51404a", "#5a4650");
        accent.setValue("#482b36");
        Button saveBranding = new Button("Сохранить оформление");
        Button uploadCover = new Button("Загрузить обложку");
        Button removeCover = new Button("Удалить обложку");
        Label coverState = new Label("Обложка не загружена");

        Runnable loadAvatar = () -> runAsync(() -> api.getBytes("/api/users/me/avatar"),
            bytes -> {
                Image image = new Image(new ByteArrayInputStream(bytes));
                if (!image.isError()) {
                    avatar.setImage(image);
                    avatar.setVisible(true);
                    avatarFallback.setVisible(false);
                }
            }, feedback);

        runAsync(() -> api.getObject("/api/users/me"), profile -> {
            displayName.setText(Objects.toString(profile.get("displayName"), ""));
            email.setText("Электронная почта: " + profile.get("email"));
            role.setText("Роль: " + ("ARTIST".equals(profile.get("role")) ? "Художник" : "Клиент"));
            bio.setText(Objects.toString(profile.get("bio"), ""));
            contactInfo.setText(Objects.toString(profile.get("contactInfo"), ""));
            specialization.setText(Objects.toString(profile.get("specialization"), ""));
            tagline.setText(Objects.toString(profile.get("tagline"), ""));
            accent.setValue(Objects.toString(profile.get("accentColor"), "#482b36"));
            coverState.setText(Boolean.TRUE.equals(profile.get("coverAvailable")) ? "Обложка загружена" : "Обложка не загружена");
            avatarFallback.setText(initials(Objects.toString(profile.get("displayName"), "ArtManager")));
            if (Boolean.TRUE.equals(profile.get("avatarAvailable"))) loadAvatar.run();
        }, feedback);

        uploadAvatar.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Выберите аватар");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                "Изображения JPEG, PNG или WebP", "*.jpg", "*.jpeg", "*.png", "*.webp"));
            File file = chooser.showOpenDialog(stage);
            if (file == null) return;
            runAsync(() -> {
                api.upload("/api/users/me/avatar", file.toPath());
                return true;
            }, result -> {
                feedback.setText("Аватар обновлён.");
                loadAvatar.run();
            }, feedback);
        });
        removeAvatar.setOnAction(e -> runAsync(() -> {
            api.delete("/api/users/me/avatar");
            return true;
        }, result -> {
            avatar.setImage(null);
            avatar.setVisible(false);
            avatarFallback.setVisible(true);
            feedback.setText("Аватар удалён.");
        }, feedback));

        saveProfile.setOnAction(e -> {
            if (displayName.getText().isBlank()) {
                feedback.setText("Имя не может быть пустым.");
                return;
            }
            Map<String,Object> request = new LinkedHashMap<>();
            request.put("displayName", displayName.getText().trim());
            request.put("bio", bio.getText().trim());
            request.put("contactInfo", contactInfo.getText().trim());
            runAsync(() -> api.patch("/api/users/me/profile", request),
                updated -> {
                    currentUser.put("displayName", updated.get("displayName"));
                    userLabel.setText(updated.get("displayName") + " · " + currentUser.get("role"));
                    avatarFallback.setText(initials(Objects.toString(updated.get("displayName"), "ArtManager")));
                    feedback.setText("Профиль сохранён.");
                }, feedback);
        });
        changePassword.setOnAction(e -> {
            if (newPassword.getText().length() < 8) {
                feedback.setText("Новый пароль должен содержать минимум 8 символов.");
                return;
            }
            if (!newPassword.getText().equals(repeatPassword.getText())) {
                feedback.setText("Новые пароли не совпадают.");
                return;
            }
            runAsync(() -> api.patch("/api/users/me/password", Map.of(
                "currentPassword", currentPassword.getText(),
                "newPassword", newPassword.getText())),
                result -> {
                    currentPassword.clear();
                    newPassword.clear();
                    repeatPassword.clear();
                    feedback.setText("Пароль успешно изменён.");
                }, feedback);
        });

        saveBranding.setOnAction(e -> {
            Map<String,Object> request = new LinkedHashMap<>();
            request.put("specialization", specialization.getText().trim());
            request.put("tagline", tagline.getText().trim());
            request.put("accentColor", accent.getValue());
            runAsync(() -> api.patch("/api/users/me/artist-branding", request),
                updated -> feedback.setText("Оформление профиля сохранено."), feedback);
        });
        uploadCover.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Выберите обложку профиля");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Изображения", "*.jpg", "*.jpeg", "*.png", "*.webp"));
            File file = chooser.showOpenDialog(stage);
            if (file == null) return;
            runAsync(() -> { api.upload("/api/users/me/cover", file.toPath()); return true; },
                result -> { coverState.setText("Обложка загружена"); feedback.setText("Обложка профиля обновлена."); }, feedback);
        });
        removeCover.setOnAction(e -> runAsync(() -> { api.delete("/api/users/me/cover"); return true; },
            result -> { coverState.setText("Обложка не загружена"); feedback.setText("Обложка удалена."); }, feedback));

        VBox avatarActions = new VBox(7, uploadAvatar, removeAvatar);
        HBox avatarHeader = new HBox(18, avatarBox, avatarActions);
        avatarHeader.setAlignment(Pos.CENTER_LEFT);
        VBox account = new VBox(8, new Label("Данные аккаунта"), displayName, email, role);
        VBox publicProfile = new VBox(8, new Label("О себе и контакты"), bio, contactInfo, saveProfile);
        VBox branding = new VBox(8, new Label("Дизайнерское оформление художника"),
            specialization, tagline, new Label("Акцентный цвет"), accent, saveBranding,
            new Label("Обложка профиля"), coverState, new HBox(8, uploadCover, removeCover));
        branding.setVisible("ARTIST".equals(currentUser.get("role")));
        branding.setManaged("ARTIST".equals(currentUser.get("role")));
        VBox security = new VBox(8, new Label("Безопасность"), currentPassword, newPassword,
            repeatPassword, changePassword);
        VBox profileContent = new VBox(12, heading, avatarHeader, account, new Separator(),
            publicProfile, branding, new Separator(), security, feedback);
        profileContent.setFillWidth(true);
        profileContent.setPadding(new Insets(4, 12, 16, 4));

        ScrollPane profileScroll = new ScrollPane(profileContent);
        profileScroll.setFitToWidth(true);
        profileScroll.setFitToHeight(false);
        profileScroll.setPannable(true);
        profileScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        profileScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        profileScroll.setMaxWidth(Double.MAX_VALUE);
        profileScroll.setStyle("-fx-background-color:transparent; -fx-background:transparent;");

        details.setFillWidth(true);
        details.getChildren().setAll(profileScroll);
        VBox.setVgrow(profileScroll, Priority.ALWAYS);
    }

    private String initials(String name) {
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 0 || parts[0].isBlank()) return "AM";
        String first = parts[0].substring(0, 1).toUpperCase(Locale.ROOT);
        if (parts.length == 1) return first;
        return first + parts[parts.length - 1].substring(0, 1).toUpperCase(Locale.ROOT);
    }

    private void refreshNotificationCount(Button button) {
        if (button == null || !api.isSignedIn()) return;
        runAsync(() -> mapper.readValue(api.get("/api/notifications"),
                new TypeReference<List<Map<String,Object>>>(){}),
            rows -> {
                Map<Long,Long> unreadByOrder = new HashMap<>();
                long total = 0;
                for (Map<String,Object> notification : rows) {
                    if (Boolean.TRUE.equals(notification.get("read"))) continue;
                    total++;
                    Object rawOrderId = notification.get("orderId");
                    if (rawOrderId instanceof Number number)
                        unreadByOrder.merge(number.longValue(),1L,Long::sum);
                }
                unreadNotificationsByOrder = unreadByOrder;
                button.setText(total > 0 ? "Уведомления · " + total : "Уведомления");
                if (dashboardOrdersList != null) dashboardOrdersList.refresh();
            }, status);
    }

    private void startNotificationPolling(Button button) {
        stopNotificationPolling();
        notificationPolling = new Timeline(new KeyFrame(Duration.seconds(30),
            event -> refreshNotificationCount(button)));
        notificationPolling.setCycleCount(Timeline.INDEFINITE);
        notificationPolling.play();
    }

    private void stopNotificationPolling() {
        if (notificationPolling != null) {
            notificationPolling.stop();
            notificationPolling = null;
        }
    }

    @Override public void stop() {
        stopNotificationPolling();
    }

    private void showNotifications(VBox details, Button button) {
        Label heading = new Label("Центр уведомлений");
        heading.setStyle("-fx-font-size:22px;-fx-font-weight:bold;");
        ListView<Map<String,Object>> items = new ListView<>();
        items.setPrefHeight(390);
        items.setCellFactory(view -> new ListCell<>() {
            @Override protected void updateItem(Map<String,Object> item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    String marker = Boolean.TRUE.equals(item.get("read")) ? "○ " : "● ";
                    String order = item.get("orderId") == null ? "" : " · Заказ #" + item.get("orderId");
                    setText(marker + item.get("title") + order + "\\n" + item.get("body") +
                        "\\n" + item.get("createdAt"));
                    setStyle(Boolean.TRUE.equals(item.get("read"))
                        ? "-fx-text-fill:#9a9096;" : "-fx-text-fill:#ded5d9;-fx-font-weight:bold;");
                }
            }
        });
        Label feedback = new Label();
        Button refresh = new Button("Обновить");
        Button markRead = new Button("Отметить прочитанным");
        Button openOrder = new Button("Открыть заказ");
        Button markAll = new Button("Прочитать всё");
        openOrder.setOnAction(e -> {
            Map<String,Object> selected = items.getSelectionModel().getSelectedItem();
            if (selected == null) { feedback.setText("Сначала выберите уведомление."); return; }
            Object rawOrderId = selected.get("orderId");
            if (!(rawOrderId instanceof Number)) { feedback.setText("У этого уведомления нет связанного заказа."); return; }
            long orderId = ((Number) rawOrderId).longValue();
            Runnable navigate = () -> {
                Map<String,Object> order = cachedOrders.stream()
                    .filter(row -> row.get("id") instanceof Number &&
                        ((Number) row.get("id")).longValue() == orderId)
                    .findFirst().orElse(null);
                if (order != null) {
                    if (!Boolean.TRUE.equals(selected.get("read"))) {
                        runAsync(() -> { api.patch("/api/notifications/" + selected.get("id") + "/read", Map.of()); return true; },
                            result -> refreshNotificationCount(button), feedback);
                    }
                    showOrder(order, details);
                } else {
                    runAsync(() -> api.getObject("/api/orders/" + orderId), orderResult -> {
                        if (!Boolean.TRUE.equals(selected.get("read"))) {
                            runAsync(() -> { api.patch("/api/notifications/" + selected.get("id") + "/read", Map.of()); return true; },
                                result -> refreshNotificationCount(button), feedback);
                        }
                        showOrder(orderResult, details);
                    }, feedback);
                }
            };
            navigate.run();
        });
        Runnable reload = () -> runAsync(
            () -> mapper.readValue(api.get("/api/notifications"), new TypeReference<List<Map<String,Object>>>(){}),
            rows -> {
                items.getItems().setAll(rows);
                if (rows.isEmpty()) feedback.setText("Уведомлений пока нет.");
                else feedback.setText("Всего уведомлений: " + rows.size());
                refreshNotificationCount(button);
            }, feedback);
        refresh.setOnAction(e -> reload.run());
        markRead.setOnAction(e -> {
            Map<String,Object> selected = items.getSelectionModel().getSelectedItem();
            if (selected == null) { feedback.setText("Выберите уведомление."); return; }
            Long id = ((Number) selected.get("id")).longValue();
            runAsync(() -> { api.patch("/api/notifications/" + id + "/read", Map.of()); return true; },
                result -> reload.run(), feedback);
        });
        markAll.setOnAction(e -> runAsync(
            () -> { api.post("/api/notifications/read-all", Map.of()); return true; },
            result -> reload.run(), feedback));
        details.getChildren().setAll(heading, items, new HBox(8, refresh, openOrder, markRead, markAll), feedback);
        reload.run();
    }

    private void loadMessages(Long id,VBox box) {
        runAsync(() -> mapper.readValue(api.get("/api/orders/"+id+"/messages"),new TypeReference<List<Map<String,Object>>>(){}),
            rows -> {
                box.getChildren().clear();
                if(rows.isEmpty()) {
                    Label empty=new Label("Здесь пока тихо. Напишите первое сообщение ✨");
                    empty.setStyle("-fx-text-fill:#81747b;-fx-padding:14;");
                    box.getChildren().add(empty);
                    return;
                }
                Long myId=currentUser.get("id") instanceof Number ? ((Number)currentUser.get("id")).longValue() : null;
                for(Map<String,Object> m:rows) {
                    Long authorId=m.get("authorId") instanceof Number ? ((Number)m.get("authorId")).longValue() : null;
                    boolean own=myId!=null && myId.equals(authorId);
                    boolean revision="REVISION_REQUEST".equals(String.valueOf(m.get("type")));
                    Label author=new Label(own ? "Вы" : String.valueOf(m.get("authorName")));
                    author.setStyle("-fx-text-fill:#b49aa5;-fx-font-size:10px;-fx-font-weight:bold;");
                    Label body=new Label(Objects.toString(m.get("body"),""));
                    body.setWrapText(true);
                    body.setMaxWidth(480);
                    body.setStyle("-fx-text-fill:#e4dbe0;-fx-font-size:12px;");
                    Label kind=new Label(revision ? "Запрос на исправления" : "Сообщение");
                    kind.setStyle(revision
                        ? "-fx-text-fill:#e0b7a4;-fx-font-size:10px;-fx-background-color:#493b2d;-fx-background-radius:8;-fx-padding:3 7 3 7;"
                        : "-fx-text-fill:#b49aa5;-fx-font-size:10px;");
                    Label time=new Label(formatChatTimestamp(m.get("createdAt")));
                    time.setStyle("-fx-text-fill:#81747b;-fx-font-size:9px;");
                    VBox bubble=new VBox(5,author,kind,body,time);
                    if(m.get("editedAt")!=null){Label edited=new Label("изменено");edited.setStyle("-fx-text-fill:#81747b;-fx-font-size:9px;");bubble.getChildren().add(edited);}
                    if(own){
                        HBox actions=new HBox(5);Button edit=new Button("Изменить"),remove=new Button("Удалить");
                        edit.setOnAction(ev->{TextInputDialog dialog=new TextInputDialog(Objects.toString(m.get("body"),""));dialog.initOwner(stage);dialog.setTitle("Изменить сообщение");dialog.setHeaderText("Отредактируйте текст");dialog.showAndWait().ifPresent(value->{if(!value.isBlank())runAsync(()->api.patch("/api/orders/"+id+"/messages/"+m.get("id"),Map.of("body",value.trim())),saved->loadMessages(id,box),status);});});
                        remove.setOnAction(ev->{Alert confirm=new Alert(Alert.AlertType.CONFIRMATION,"Сообщение будет удалено у обоих участников.",ButtonType.CANCEL,ButtonType.OK);confirm.initOwner(stage);confirm.setHeaderText("Удалить сообщение?");confirm.showAndWait().filter(choice->choice==ButtonType.OK).ifPresent(choice->runAsync(()->{api.delete("/api/orders/"+id+"/messages/"+m.get("id"));return true;},saved->loadMessages(id,box),status));});
                        actions.getChildren().addAll(edit,remove);bubble.getChildren().add(actions);
                    }
                    bubble.setMaxWidth(520);
                    bubble.setPadding(new Insets(9,12,9,12));
                    bubble.setStyle(own
                        ? "-fx-background-color:#482b36;-fx-background-radius:12 12 3 12;"
                        : "-fx-background-color:#211b21;-fx-background-radius:12 12 12 3;-fx-border-color:#40313a;-fx-border-radius:12 12 12 3;");
                    HBox line=new HBox(bubble);
                    line.setAlignment(own ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
                    box.getChildren().add(line);
                }
            },status);
    }

    private String formatChatTimestamp(Object raw) {
        if(raw==null) return "";
        try {
            return java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy · HH:mm")
                .withZone(java.time.ZoneId.systemDefault())
                .format(java.time.Instant.parse(String.valueOf(raw)));
        } catch(Exception ignored) { return String.valueOf(raw); }
    }
    private void loadAttachments(Long id,VBox box) {
        runAsync(() -> mapper.readValue(api.get("/api/orders/"+id+"/attachments"),new TypeReference<List<Map<String,Object>>>(){}),
            rows -> {
                box.getChildren().clear();
                if (rows.isEmpty()) { box.getChildren().add(new Label("Вложений пока нет.")); return; }
                for (Map<String,Object> item : rows) {
                    Long attachmentId=((Number)item.get("id")).longValue();
                    String filename=String.valueOf(item.get("filename"));
                    String contentType=String.valueOf(item.getOrDefault("contentType",""));
                    long sizeBytes=((Number)item.getOrDefault("sizeBytes",0)).longValue();
                    boolean canDelete=Boolean.TRUE.equals(item.get("canDelete"));
                    Label name=new Label(filename);
                    name.setWrapText(true);
                    Label meta=new Label(item.get("uploadedBy")+" · "+formatFileSize(sizeBytes));
                    meta.setStyle("-fx-text-fill:#a994a0;-fx-font-size:11px;");
                    String fileUrl="/api/orders/"+id+"/attachments/"+attachmentId+"/file";
                    HBox actions=attachmentActions(id,attachmentId,filename,canDelete,box);
                    if (contentType.startsWith("image/")) {
                        VBox imageCard=new VBox(6,name,new Label("Загрузка изображения…"),meta,actions);
                        imageCard.setPadding(new Insets(9));
                        imageCard.setMaxWidth(250);
                        imageCard.setStyle("-fx-background-color:#211b21;-fx-background-radius:10;-fx-border-color:#482b36;-fx-border-radius:10;");
                        box.getChildren().add(imageCard);
                        runAsync(() -> api.getBytes(fileUrl), bytes -> {
                            Image image=new Image(new ByteArrayInputStream(bytes),210,150,true,true);
                            if (image.isError()) {
                                imageCard.getChildren().set(1,new Label("Не удалось показать миниатюру"));
                                return;
                            }
                            ImageView thumbnail=new ImageView(image);
                            thumbnail.setFitWidth(210); thumbnail.setFitHeight(150);
                            thumbnail.setPreserveRatio(true); thumbnail.setSmooth(true);
                            thumbnail.setOnMouseClicked(e -> showChatImagePreview(filename,bytes));
                            thumbnail.setStyle("-fx-cursor:hand;");
                            Label hint=new Label("Нажмите, чтобы увеличить");
                            hint.setStyle("-fx-text-fill:#b49aa5;-fx-font-size:10px;");
                            imageCard.getChildren().set(1,new VBox(4,thumbnail,hint));
                        },status);
                    } else {
                        Label pdfIcon=new Label("PDF");
                        pdfIcon.setStyle("-fx-font-size:18px;-fx-font-weight:bold;-fx-text-fill:#d8cfd2;-fx-background-color:#482b36;-fx-background-radius:7;-fx-padding:9 11 9 11;");
                        Button open=new Button("Открыть PDF");
                        open.setOnAction(e -> runAsync(() -> api.getBytes(fileUrl),
                            bytes -> openChatAttachment(filename,bytes),status));
                        VBox info=new VBox(4,name,meta,actions);
                        HBox card=new HBox(12,pdfIcon,info,open);
                        card.setAlignment(Pos.CENTER_LEFT);
                        card.setPadding(new Insets(10));
                        card.setStyle("-fx-background-color:#211b21;-fx-background-radius:10;-fx-border-color:#482b36;-fx-border-radius:10;");
                        box.getChildren().add(card);
                    }
                }
            },status);
    }

    private HBox attachmentActions(Long orderId,Long attachmentId,String filename,boolean canDelete,VBox box) {
        Button download=new Button("Скачать");
        download.setOnAction(e -> {
            FileChooser chooser=new FileChooser();
            chooser.setTitle("Сохранить вложение");
            chooser.setInitialFileName(filename);
            File destination=chooser.showSaveDialog(stage);
            if(destination==null) return;
            runAsync(() -> {
                byte[] bytes=api.getBytes("/api/orders/"+orderId+"/attachments/"+attachmentId+"/file");
                java.nio.file.Files.write(destination.toPath(),bytes);
                return destination.toPath();
            },saved -> status.setText("Файл сохранён: "+saved),status);
        });
        HBox actions=new HBox(6,download);
        if(canDelete) {
            Button delete=new Button("Удалить");
            delete.setOnAction(e -> {
                Alert confirm=new Alert(Alert.AlertType.CONFIRMATION);
                confirm.initOwner(stage);
                confirm.setTitle("Удаление вложения");
                confirm.setHeaderText("Удалить файл «"+filename+"»?");
                confirm.setContentText("Файл будет удалён из переписки без возможности восстановления.");
                confirm.getButtonTypes().setAll(ButtonType.CANCEL,ButtonType.OK);
                confirm.showAndWait().filter(choice->choice==ButtonType.OK).ifPresent(choice ->
                    runAsync(() -> { api.delete("/api/orders/"+orderId+"/attachments/"+attachmentId); return true; },
                        result -> { status.setText("Вложение удалено."); loadAttachments(orderId,box); },status));
            });
            actions.getChildren().add(delete);
        }
        return actions;
    }

    private String formatFileSize(long bytes) {
        if (bytes < 1024) return bytes + " Б";
        if (bytes < 1024 * 1024) return String.format(Locale.ROOT,"%.1f КБ",bytes / 1024.0);
        return String.format(Locale.ROOT,"%.1f МБ",bytes / (1024.0 * 1024.0));
    }

    private void showChatImagePreview(String filename, byte[] bytes) {
        Image image=new Image(new ByteArrayInputStream(bytes));
        if (image.isError()) { status.setText("Не удалось открыть изображение: "+filename); return; }
        ImageView view=new ImageView(image);
        view.setPreserveRatio(true); view.setSmooth(true);
        view.setFitWidth(1100); view.setFitHeight(800);
        ScrollPane scroll=new ScrollPane(view);
        scroll.setFitToWidth(true); scroll.setFitToHeight(true);
        Stage previewStage=new Stage();
        previewStage.initOwner(stage);
        previewStage.setTitle(filename);
        Scene previewScene=new Scene(new StackPane(scroll),900,650);
        applyTheme(previewScene);
        previewStage.setScene(previewScene);
        previewStage.show();
    }

    private void openChatAttachment(String filename, byte[] bytes) {
        try {
            String safeName=filename.replaceAll("[^a-zA-Z0-9._-]","_");
            String suffix=safeName.contains(".")?safeName.substring(safeName.lastIndexOf(".")):"";
            java.nio.file.Path temp=java.nio.file.Files.createTempFile("artmanager-",suffix);
            java.nio.file.Files.write(temp,bytes);
            if (java.awt.Desktop.isDesktopSupported()) java.awt.Desktop.getDesktop().open(temp.toFile());
            else status.setText("Файл сохранён во временную папку: "+temp);
        } catch(Exception ex) { status.setText("Не удалось открыть вложение: "+ex.getMessage()); }
    }

    private void loadReferences(Long id,VBox box) {
        runAsync(() -> mapper.readValue(api.get("/api/orders/"+id+"/references"),new TypeReference<List<Map<String,Object>>>(){}),
            rows -> {
                box.getChildren().clear();
                if (rows.isEmpty()) {
                    box.getChildren().add(new Label("Референсов пока нет."));
                    return;
                }
                for (Map<String,Object> reference : rows) {
                    Long referenceId = ((Number) reference.get("id")).longValue();
                    String filename = String.valueOf(reference.get("filename"));
                    Label details = new Label(filename + " · " + reference.get("sizeBytes") + " байт");
                    Button preview = new Button("Открыть изображение");
                    preview.setOnAction(e -> runAsync(
                        () -> api.getBytes("/api/orders/" + id + "/references/" + referenceId + "/file"),
                        bytes -> showReferencePreview(filename, bytes), status));
                    HBox row = new HBox(10, details, preview);
                    row.setAlignment(Pos.CENTER_LEFT);
                    box.getChildren().add(row);
                }
            },status);
    }

    private void showReferencePreview(String filename, byte[] bytes) {
        Image image = new Image(new ByteArrayInputStream(bytes));
        if (image.isError()) {
            status.setText("Не удалось открыть изображение: " + filename);
            return;
        }
        ImageView view = new ImageView(image);
        view.setPreserveRatio(true);
        view.setSmooth(true);
        view.setFitWidth(1000);
        view.setFitHeight(720);
        ScrollPane scroll = new ScrollPane(view);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        Stage previewStage = new Stage();
        previewStage.initOwner(stage);
        previewStage.setTitle("Референс: " + filename);
        Scene previewScene = new Scene(new StackPane(scroll), 900, 650);
        applyTheme(previewScene);
        previewStage.setScene(previewScene);
        previewStage.show();
    }
    private void loadHistory(Long id,VBox box) {
        runAsync(() -> mapper.readValue(api.get("/api/orders/"+id+"/history"),new TypeReference<List<Map<String,Object>>>(){}),
            rows -> { box.getChildren().clear(); for(Map<String,Object> h:rows) box.getChildren().add(
                new Label(h.get("changedBy")+": "+h.get("previousStatus")+" → "+h.get("newStatus")+" · "+h.get("createdAt"))); },status);
    }

    private <T> void runAsync(CallableTask<T> work, java.util.function.Consumer<T> success, Label feedback) {
        feedback.setText("Загрузка...");
        Task<T> task=new Task<>() { @Override protected T call() throws Exception { return work.run(); } };
        task.setOnSucceeded(e -> success.accept(task.getValue()));
        task.setOnFailed(e -> feedback.setText("Ошибка: "+task.getException().getMessage()));
        Thread thread=new Thread(task,"artmanager-api"); thread.setDaemon(true); thread.start();
    }
    private void applyTheme(Scene scene) {
        var stylesheet = getClass().getResource("/styles.css");
        if (stylesheet != null) scene.getStylesheets().add(stylesheet.toExternalForm());
    }

    private TextField field(String prompt) { TextField f=new TextField(); f.setPromptText(prompt); return f; }
    @FunctionalInterface private interface CallableTask<T> { T run() throws Exception; }

    public static void main(String[] args) { launch(args); }
}
