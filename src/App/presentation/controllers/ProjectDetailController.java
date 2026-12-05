package App.presentation.controllers;

import java.io.IOException;
import java.net.URL;
import java.sql.Date;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.ArrayList;
import java.util.ResourceBundle;

import App.IntroPageAdmin;
import App.services.ProjectManagementFacade;
import App.IntroPageEmployee;
import App.dao.entities.Client;
import App.dao.entities.Task;
import App.dao.repositories.ClientRepository;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.EmployeeRepository;
import App.dao.repositories.TaskRepository;
import App.dao.repositories.ProjectRepository.NewProject;
import App.dao.repositories.ProjectRepository.ProjectSummary;
import App.chart.DateAxis;
import App.chart.GanttChartController;
import App.chart.GanttChartController.ExtraData;
import App.patterns.adapter.FacadeGanttDataAdapter;
import App.patterns.adapter.GanttChartDataSource;
import App.patterns.observer.Observer;
import App.patterns.observer.ProjectSubject;
import com.jfoenix.controls.*;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.util.StringConverter;


public class ProjectDetailController implements Initializable, Observer {

    public TableView<Task> tableview;
    public TableColumn<Task,String> TaskName;
    public TableColumn<Task,String> TaskTime;
    public TableColumn<Task,String> TaskStartDate;
    public TableColumn<Task,String> TaskEndDate;
    public TableColumn<Task,String> TaskProgress;
    public TableColumn<Task,String> TaskColor;
    public TableColumn<Task,String> TaskDependency;
    public TableColumn<Task,String> TaskAssinged;
    public JFXButton DeleteTaskButton;
    public Label isidexist;
    public JFXButton btnProjectDetail;
    public JFXButton searchproject;
    public JFXButton GanttChartButton;
    public JFXButton homeBackBtn;

    Stage stage;
    Parent root;

    //Error messages used when changing the end_date value
    final private String NO_START_DATE_ERROR = "Date de début ne peut être vide!";
    final private String INVALID_END_DATE = "Date de fin doit être suppérieure à la date de début!";

    private String userRole;
    private int adminId;
    private int employeeId;
    private ProjectManagementFacade facade;
    private ProjectRepository projectRepository;
    private ClientRepository clientRepository;
    private TaskRepository taskRepository;
    private EmployeeRepository employeeRepository;
    private int persistedProjectId;
    private ProjectMode mode = ProjectMode.UNINITIALIZED;
    private volatile boolean disposed;
    private boolean publishingOwnMutation;

    private enum ProjectMode {
        UNINITIALIZED, CREATING, SAVING, EXISTING
    }

    public void setFacade(ProjectManagementFacade facade) {
        this.facade = Objects.requireNonNull(facade);
    }

    public void setRepositories(ProjectRepository projects, ClientRepository clients,
                                TaskRepository tasks, EmployeeRepository employees) {
        projectRepository = Objects.requireNonNull(projects);
        clientRepository = Objects.requireNonNull(clients);
        taskRepository = Objects.requireNonNull(tasks);
        employeeRepository = Objects.requireNonNull(employees);
    }

    public String getUserRole() {
        return userRole;
    }

    public void setUserRole(String userRole) {
        this.userRole = userRole;
    }

    public int getAdminId() {
        return adminId;
    }

    public void setAdminId(int adminId) {
        this.adminId = adminId;
    }

    public int getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(int employeeId) {
        this.employeeId = employeeId;
    }



    @FXML
    JFXTextField ProjectID;
    @FXML
    JFXTextField ProjectName;
    @FXML
    JFXTextField esti_time;
    @FXML
    JFXDatePicker start_date = new JFXDatePicker();
    LocalDate start_dateValue = start_date.getValue();
    @FXML
    JFXDatePicker end_date = new JFXDatePicker();
    LocalDate end_dateValue = end_date.getValue();
    @FXML
    Label invalid_date_label = new Label();
    @FXML
    private JFXButton btnAddTask;
    @FXML
    private JFXButton LoadTaskButton;
    @FXML
    private JFXButton allproject;

    public JFXTextField getProjectID() {
        return ProjectID;
    }

    public JFXTextField getProjectName() {
        return ProjectName;
    }

    public void setProjectID(String projectID) {
        ProjectID.setText(projectID);
    }

    public void setProjectName(String projectName) {
        ProjectName.setText(projectName);
    }

    public void setEsti_time(String esti_time) {
        this.esti_time.setText(esti_time);
    }

    public JFXDatePicker getStart_date() {
        return start_date;
    }

    public void setStart_date(LocalDate start_date) {
        this.start_date.setValue(start_date);
    }

    public LocalDate getStart_dateValue() {
        return start_dateValue;
    }

    public void setStart_dateValue(LocalDate start_dateValue) {
        this.start_dateValue = start_dateValue;
    }

    public JFXDatePicker getEnd_date() {
        return end_date;
    }

    public void setEnd_date(LocalDate end_date) {
        this.end_date.setValue(end_date);
    }

    public LocalDate getEnd_dateValue() {
        return end_dateValue;
    }

    public void setEnd_dateValue(LocalDate end_dateValue) {
        this.end_dateValue = end_dateValue;
    }

    public void openNewProject() {
        if (!"ADMIN_AUTH".equals(getUserRole())) {
            return;
        }

        persistedProjectId = 0;
        mode = ProjectMode.CREATING;
        var options = facade.prepareNewProject();
        options.suggestedId().ifPresent(id -> setProjectID(Integer.toString(id)));
        options.clients().ifPresent(clients -> projectClient.getItems().setAll(clients));
        if (options.suggestedId().isEmpty() || options.clients().isEmpty()) {
            showProjectError("Impossible de préparer le nouveau projet.");
        }
    }

    public void showExistingProject(ProjectSummary summary) {
        mode = ProjectMode.EXISTING;
        var project = summary.project();
        persistedProjectId = project.id();
        setProjectID(Integer.toString(project.id()));
        setProjectName(project.name());
        setStart_date(project.startDate());
        setEnd_date(project.endDate());
        long days = ChronoUnit.DAYS.between(project.startDate(), project.endDate()) + 1;
        setEsti_time(" " + days + " jours");
        ClientNameText.setText(summary.clientName());
        ClientNameText.setDisable(false);
        projectClient.setVisible(false);
        getProjectID().setDisable(true);
        getProjectName().setEditable(false);
        getStart_date().setDisable(true);
        getEnd_date().setDisable(true);
        getEsti_time().setEditable(false);
        if ("EMPLOYEE_AUTH".equals(getUserRole())) {
            userIsEmployee();
        }
    }

    private void insertProjectInfo() {
        LocalDate start = start_date.getValue();
        LocalDate end = end_date.getValue();
        if (start == null) {
            showProjectError(NO_START_DATE_ERROR);
            return;
        }
        if (end == null || end.isBefore(start)) {
            showProjectError(INVALID_END_DATE);
            return;
        }

        long days = ChronoUnit.DAYS.between(start, end) + 1;
        if (days > Integer.MAX_VALUE) {
            showProjectError("Durée du projet invalide.");
            return;
        }
        setEsti_time(" " + days + " jours");

        String name = getProjectName().getText();
        if (name == null || name.isBlank()) {
            showProjectError("Saisissez le nom du projet.");
            return;
        }

        Client selectedClient = projectClient.getValue();
        int clientId = selectedClient == null ? 0 : parsePositiveId(selectedClient.getClientId());
        if (clientId == 0) {
            showProjectError("Sélectionnez un client.");
            return;
        }
        int projectId = parsePositiveId(getProjectID().getText());
        if (projectId == 0) {
            showProjectError("Identifiant de projet invalide.");
            return;
        }

        mode = ProjectMode.SAVING;
        try {
            var result = facade.createProjectWithTasks(
                    new NewProject(projectId, name, start, end, (int) days, clientId), List.of());
            if (result != ProjectRepository.CreationResult.CREATED) {
                mode = ProjectMode.CREATING;
                showProjectError("Impossible d'ajouter le projet.");
                return;
            }
        } catch (IllegalStateException | IllegalArgumentException e) {
            mode = ProjectMode.CREATING;
            showProjectError("Impossible d'ajouter le projet.");
            return;
        }

        persistedProjectId = projectId;
        mode = ProjectMode.EXISTING;
        invalid_date_label.setVisible(false);
        getProjectName().setDisable(true);
        getProjectID().setDisable(true);
        getStart_date().setDisable(true);
        getEnd_date().setDisable(true);
        projectClient.setDisable(true);
    }

    private int parsePositiveId(String value) {
        try {
            return Math.max(0, Integer.parseInt(value));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void showProjectError(String message) {
        invalid_date_label.setText(message);
        invalid_date_label.setVisible(true);
    }

    @FXML
    public JFXTextField getEsti_time() {
        return esti_time;
    }

    @FXML
    private void showDays(ActionEvent event) {
        if (mode == ProjectMode.CREATING) {
            if (start_date.getValue() == null && end_date.getValue() != null) {
                end_date.setValue(null);
            }
            insertProjectInfo();
        }
    }

    @FXML
    private void startDateChanged(ActionEvent event) {
        if (mode == ProjectMode.CREATING) {
            if (end_date.getValue() != null) {
                showDays(event);
            } else {
                invalid_date_label.setVisible(false);
            }
        }
    }

    @FXML
    private void AddTask(ActionEvent event) {
        if (event.getSource() != btnAddTask || !"ADMIN_AUTH".equals(getUserRole())) {
            return;
        }
        if (persistedProjectId <= 0) {
            showProjectError("Enregistrez le projet avant d'ajouter une tâche.");
            return;
        }

        FXMLLoader loader = new FXMLLoader(getClass().getResource("../views/addtask.fxml"));
        try {
            Parent root = loader.load();
            AddtaskController controller = loader.getController();
            controller.openProject(persistedProjectId, getProjectName().getText(), facade, taskRepository);
            Stage taskStage = new Stage();
            taskStage.setTitle("Ajouter une tâche");
            taskStage.setScene(new Scene(root));
            taskStage.showAndWait();
            if (controller.wasCreated()) {
                getTableData();
            }
        } catch (IOException | IllegalStateException e) {
            showProjectError("Impossible d'ouvrir le formulaire de tâche.");
        }
    }

    public void getTableData() {
        if (persistedProjectId <= 0) {
            return;
        }
        try {
            tableview.getItems().setAll(taskRepository.findByProjectId(persistedProjectId));
        } catch (IllegalStateException e) {
            showProjectError("Impossible de charger les tâches.");
        }
    }

    public void LoadTaskHandle(ActionEvent event) {
        if (event.getSource() == LoadTaskButton) {
            getTableData();
        }
    }

    public void onEditProgress(TableColumn.CellEditEvent<Task, String> event) {
        if (!"ADMIN_AUTH".equals(getUserRole()) || persistedProjectId <= 0 || event.getRowValue() == null) {
            tableview.refresh();
            return;
        }
        Task task = event.getRowValue();
        String progress = event.getNewValue();
        if (progress == null || progress.length() > 100) {
            showProjectError("Progression invalide.");
            tableview.refresh();
            return;
        }
        try {
            if (reportMutation(taskRepository.updateProgress(persistedProjectId, task.getTaskName(), progress))) {
                task.setTaskProgress(progress);
                publishOwnTaskEvent("TASK_UPDATED", task);
            }
        } catch (IllegalStateException | IllegalArgumentException e) {
            showProjectError("Impossible de modifier la progression.");
        } finally {
            tableview.refresh();
        }
    }

    private boolean reportMutation(TaskRepository.MutationResult result) {
        switch (result) {
            case APPLIED -> {
                invalid_date_label.setVisible(false);
                return true;
            }
            case NOT_FOUND -> showProjectError("Tâche introuvable.");
            case AMBIGUOUS -> showProjectError("Plusieurs tâches portent ce nom dans le projet.");
        }
        return false;
    }

    public JFXTextField ClientNameText;
    public ChoiceBox<Client> projectClient;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        ProjectSubject.getInstance().attach(this);

        TaskName.setCellValueFactory(new PropertyValueFactory<>("TaskName"));
        TaskTime.setCellValueFactory(new PropertyValueFactory<>("TaskTime"));
        TaskStartDate.setCellValueFactory(new PropertyValueFactory<>("TaskStartDate"));
        TaskEndDate.setCellValueFactory(new PropertyValueFactory<>("TaskEndDate"));
        TaskProgress.setCellValueFactory(new PropertyValueFactory<>("TaskProgress"));
        TaskColor.setCellValueFactory(new PropertyValueFactory<>("TaskColor"));
        TaskDependency.setCellValueFactory(new PropertyValueFactory<>("TaskDependency"));
        TaskAssinged.setCellValueFactory(new PropertyValueFactory<>("TaskAssinged"));

        tableview.setEditable(true);
        TaskProgress.setCellFactory(TextFieldTableCell.forTableColumn());

        ClientNameText.setDisable(true);

        projectClient.setConverter(new StringConverter<>() {
            @Override
            public String toString(Client client) {
                return client == null ? "" : client.getClientId() + " - " + client.getClientName();
            }

            @Override
            public Client fromString(String text) {
                return null;
            }
        });
        projectClient.valueProperty().addListener((observable, previous, selected) -> saveWhenReady());
        ProjectName.setOnAction(event -> saveWhenReady());

        tableview.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (oldScene != null && newScene == null) {
                dispose();
            } else if (newScene != null) {
                newScene.windowProperty().addListener((wObs, oldWindow, newWindow) -> {
                    if (newWindow != null) {
                        newWindow.setOnHidden(e -> dispose());
                    }
                });
            }
        });
    }

    private void saveWhenReady() {
        if (mode == ProjectMode.CREATING && start_date.getValue() != null && end_date.getValue() != null
                && projectClient.getValue() != null && !ProjectName.getText().isBlank()) {
            insertProjectInfo();
        }
    }

    public void DeleteTaskHandle(ActionEvent event) {
        if (event.getSource() != DeleteTaskButton || !"ADMIN_AUTH".equals(getUserRole()) || persistedProjectId <= 0) {
            return;
        }
        Task selected = tableview.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        try {
            if (reportMutation(taskRepository.delete(persistedProjectId, selected.getTaskName()))) {
                tableview.getItems().remove(selected);
                publishOwnTaskEvent("TASK_DELETED", selected);
            }
        } catch (IllegalStateException | IllegalArgumentException e) {
            showProjectError("Impossible de supprimer la tâche.");
        }
    }

    public void allproject(ActionEvent event) {
        if (event.getSource() != allproject) {
            return;
        }

        FXMLLoader loader = new FXMLLoader(getClass().getResource("../views/projectsummary.fxml"));
        try {
            Parent root = loader.load();
            ProjectSummaryController controller = loader.getController();
            controller.setRepositories(projectRepository, clientRepository, taskRepository, employeeRepository);
            controller.setFacade(facade);
            controller.setUserRole(getUserRole());
            controller.setAdminId(getAdminId());
            controller.setEmployeeId(getEmployeeId());
            controller.initializeProjects(getUserRole());
            stage = (Stage) allproject.getScene().getWindow();
            dispose();
            stage.setScene(new Scene(root));
            stage.show();
        } catch (IOException | IllegalStateException e) {
            e.printStackTrace();
        }
    }

    public void ProjectDetail(ActionEvent event) {
        if (event.getSource() != btnProjectDetail || !"ADMIN_AUTH".equals(getUserRole())) {
            return;
        }

        FXMLLoader loader = new FXMLLoader(getClass().getResource("../views/projectdetail.fxml"));
        try {
            Parent root = loader.load();
            ProjectDetailController controller = loader.getController();
            controller.setRepositories(projectRepository, clientRepository, taskRepository, employeeRepository);
            controller.setFacade(facade);
            controller.setUserRole(getUserRole());
            controller.setAdminId(getAdminId());
            controller.openNewProject();
            stage = (Stage) btnProjectDetail.getScene().getWindow();
            dispose();
            stage.setScene(new Scene(root));
            stage.show();
        } catch (IOException | IllegalStateException e) {
            e.printStackTrace();
        }
    }

    public void showGanttChart(ActionEvent event) {
        if (event.getSource() != GanttChartButton) {
            return;
        }
        if (persistedProjectId <= 0) {
            showProjectError("Enregistrez le projet avant d'afficher le diagramme.");
            return;
        }
        var data = facade.getProjectGanttData(persistedProjectId);
        switch (data.status()) {
            case DATES_UNAVAILABLE -> {
                showProjectError("Impossible de charger les dates du projet.");
                return;
            }
            case DATES_NOT_FOUND -> {
                showProjectError("Dates du projet introuvables.");
                return;
            }
            case TASKS_UNAVAILABLE -> {
                showProjectError("Impossible de charger les tâches du diagramme.");
                return;
            }
            case READY -> { }
        }

        GanttChartDataSource chartDataSource;
        try {
            chartDataSource = new FacadeGanttDataAdapter(data);
        } catch (IllegalStateException | IllegalArgumentException e) {
            showProjectError("Impossible de charger les tâches du diagramme.");
            return;
        }

        final DateAxis xAxis = new DateAxis();
        final CategoryAxis yAxis = new CategoryAxis();

        final GanttChartController<java.util.Date, String> chart = new GanttChartController<>(xAxis, yAxis);
        xAxis.setLabel("");
        xAxis.setTickLabelFill(Color.DARKRED);
        xAxis.setTickLabelGap(10);
        xAxis.setLowerBound(chartDataSource.getLowerBound());
        xAxis.setUpperBound(chartDataSource.getUpperBound());
        xAxis.averageTickGap();
        xAxis.setTickLength(15);
        xAxis.setMaxWidth(1000);
        xAxis.setMinWidth(1000);
        xAxis.setAutoRanging(false);
        xAxis.setTickLabelRotation(90);

        yAxis.setLabel("");
        yAxis.setTickLabelFill(Color.GREEN);
        yAxis.setTickLabelGap(10);
        yAxis.setCategories(FXCollections.observableArrayList(chartDataSource.getCategoryNames()));

        chart.setTitle(getProjectName().getText());
        chart.setLegendVisible(false);
        chart.setBlockHeight(50);
        chart.getData().addAll(chartDataSource.buildSeries(xAxis::getDisplayPositionDate));

        chart.getStylesheets().add(getClass().getResource("/App/chart/GanttChart.css").toExternalForm());

        Scene scene = new Scene(chart, 1200, 600);
        stage = (Stage) GanttChartButton.getScene().getWindow();
        dispose();
        stage.setX(scene.getX() + 50);
        stage.setScene(scene);
        stage.show();
    }

    public void homeBackBtnAction(ActionEvent event) {
        if (event.getSource() != homeBackBtn) {
            return;
        }

        boolean admin = "ADMIN_AUTH".equals(getUserRole());
        FXMLLoader loader = dashboardLoader(admin);
        try {
            Parent root = loader.load();
            if (admin) {
                IntroPageAdmin controller = loader.getController();
                controller.setAdminId(getAdminId());
                controller.setUserRole(getUserRole());
                controller.getAdminName(getAdminId());
            } else {
                IntroPageEmployee controller = loader.getController();
                controller.setEmployeeId(getEmployeeId());
                controller.setUserRole(getUserRole());
                controller.getEmployeeName(getEmployeeId());
                controller.getProjectTableData();
            }
            stage = (Stage) homeBackBtn.getScene().getWindow();
            dispose();
            stage.setScene(new Scene(root));
            if (!admin) {
                stage.centerOnScreen();
            }
            stage.show();
        } catch (IOException | IllegalStateException e) {
            e.printStackTrace();
        }
    }

    FXMLLoader dashboardLoader(boolean admin) {
        String view = admin ? "intropageadmin.fxml" : "intropageemployee.fxml";
        FXMLLoader loader = new FXMLLoader(getClass().getResource("../views/" + view));
        loader.setControllerFactory(type -> admin
                ? new IntroPageAdmin(projectRepository, clientRepository, taskRepository, employeeRepository, facade)
                : new IntroPageEmployee(projectRepository, clientRepository, taskRepository, employeeRepository, facade));
        return loader;
    }

    public void userIsEmployee(){
            btnAddTask.setDisable(true);
            DeleteTaskButton.setDisable(true);
            btnProjectDetail.setDisable(true);
            tableview.setEditable(false);
    }


    private void publishOwnTaskEvent(String eventType, Object payload) {
        publishingOwnMutation = true;
        try {
            TaskNotifications.publish(eventType, payload);
        } finally {
            publishingOwnMutation = false;
        }
    }

    public void dispose() {
        disposed = true;
        ProjectSubject.getInstance().detach(this);
    }

    @Override
    public void update(String eventType, Object data) {
        if (disposed || publishingOwnMutation || !isRelevantTaskEvent(eventType, data)) {
            return;
        }
        Runnable refresh = () -> {
            if (!disposed) {
                getTableData();
            }
        };
        if (Platform.isFxApplicationThread()) {
            refresh.run();
        } else {
            Platform.runLater(refresh);
        }
    }

    private boolean isRelevantTaskEvent(String eventType, Object data) {
        if (persistedProjectId <= 0 || taskRepository == null || tableview == null) {
            return false;
        }
        boolean supportedEvent = "TASK_UPDATED".equals(eventType)
                || "TASK_DELETED".equals(eventType)
                || "TASK_ADDED".equals(eventType)
                || "TASK_ASSIGNED".equals(eventType);
        if (!supportedEvent) {
            return false;
        }
        if (data instanceof TaskRepository.NewTask newTask) {
            return newTask.projectId() == persistedProjectId;
        }
        if (data instanceof TaskRepository.TaskAssignment assignment) {
            return assignment.projectId() == persistedProjectId;
        }
        if (data instanceof Integer projectId) {
            return projectId == persistedProjectId;
        }
        return data instanceof Task;
    }
}
