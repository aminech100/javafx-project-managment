package App.presentation.controllers;

import java.io.IOException;
import java.net.URL;
import java.sql.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.ArrayList;
import java.util.ResourceBundle;

import App.IntroPageAdmin;
import App.IntroPageEmployee;
import App.dao.entities.Client;
import App.dao.entities.Task;
import App.dao.repositories.ClientRepository;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.ProjectRepository.NewProject;
import App.dao.repositories.ProjectRepository.ProjectSummary;
import App.chart.DateAxis;
import App.chart.GanttChartController;
import App.chart.GanttChartController.ExtraData;
import com.jfoenix.controls.*;
import javafx.collections.FXCollections;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import App.dao.*;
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


public class ProjectDetailController implements Initializable {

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
    private ProjectRepository projectRepository;
    private ClientRepository clientRepository;
    private ProjectMode mode = ProjectMode.UNINITIALIZED;

    private enum ProjectMode {
        UNINITIALIZED, CREATING, SAVING, EXISTING
    }

    public void setRepositories(ProjectRepository projects, ClientRepository clients) {
        projectRepository = Objects.requireNonNull(projects);
        clientRepository = Objects.requireNonNull(clients);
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

        mode = ProjectMode.CREATING;
        try {
            setProjectID(Integer.toString(projectRepository.suggestNextId()));
            projectClient.getItems().setAll(clientRepository.findAll());
        } catch (IllegalStateException e) {
            showProjectError("Impossible de préparer le nouveau projet.");
        }
    }

    public void showExistingProject(ProjectSummary summary) {
        mode = ProjectMode.EXISTING;
        var project = summary.project();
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
            projectRepository.add(new NewProject(projectId, name, start, end, (int) days, clientId));
        } catch (IllegalStateException e) {
            mode = ProjectMode.CREATING;
            showProjectError("Impossible d'ajouter le projet.");
            return;
        }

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
        if (event.getSource() == btnAddTask) {

            FXMLLoader Loader = new FXMLLoader();

            //load up OTHER FXML document

            Loader.setLocation(getClass().getResource("../views/addtask.fxml"));
            try{
                Loader.load();
            } catch (Exception e){
                e.printStackTrace();
            }

            AddtaskController addtaskController = Loader.getController();
            addtaskController.setProjectName(getProjectName());
            addtaskController.setProject_id_task(getProjectID());
            addtaskController.getDependencyList();
            addtaskController.getEmployeeList();

            Parent p = Loader.getRoot();
            Stage stage = new Stage();
            Scene scene = new Scene(p);
            stage.setTitle("Ajouter une tâche");
            stage.setScene(scene);
            stage.showAndWait();

        }
    }

    public void getTableData(){
        //Clear the all column data from table
        tableview.getItems().clear();

        try {
            SingletonConnexionDB singletonConnexionDB =SingletonConnexionDB.getInstance();
            Connection connection= singletonConnexionDB.getConnection();

            Statement statement = connection.createStatement();
            String taskSql = "SELECT task_name, task_time, task_start_date, task_end_date, progress, color, dependency, EMPLOYEE.name as assignedName FROM PROJECT_TASK JOIN EMPLOYEE ON PROJECT_TASK.assigned = EMPLOYEE.id WHERE PROJECT_TASK.id="+getProjectID().getText();
            ResultSet taskResultSet = statement.executeQuery(taskSql);

            while (taskResultSet.next()) {
                String task_name = taskResultSet.getString("task_name");
                String time = taskResultSet.getString("task_time");
                String task_start_date = taskResultSet.getString("task_start_date");
                String task_end_date = taskResultSet.getString("task_end_date");
                String progress = taskResultSet.getString("progress");
                String color = taskResultSet.getString("color");
                String dependency = taskResultSet.getString("dependency");
                String assigned = taskResultSet.getString("assignedName");

                Task task = new Task.Builder(task_name)
                        .taskTime(time)
                        .taskStartDate(task_start_date)
                        .taskEndDate(task_end_date)
                        .taskProgress(progress)
                        .taskColor(color)
                        .taskDependency(dependency)
                        .taskAssigned(assigned)
                        .build();
                tableview.getItems().add(task);
            }
            taskResultSet.close();
            statement.close();
            connection.close();
        }
        catch (Exception e){
            e.printStackTrace();
        }
    }

    public void LoadTaskHandle(ActionEvent event) {
        if(event.getSource() == LoadTaskButton) {
            getTableData();
        }
    }

    public void onEditProgress(TableColumn.CellEditEvent<Task,String> taskStringCellEditEvent) throws SQLException {
        Task task = tableview.getSelectionModel().getSelectedItem();
        task.setTaskProgress(taskStringCellEditEvent.getNewValue());

        SingletonConnexionDB singletonConnexionDB =SingletonConnexionDB.getInstance();
        Connection connection= singletonConnexionDB.getConnection();

        String sql = "UPDATE project_task SET progress= '"+task.getTaskProgress()+"' WHERE task_name='"+task.getTaskName()+"'";

        Statement statement = connection.createStatement();

        statement.executeUpdate(sql);

        statement.close();
        connection.close();
    }

    public JFXTextField ClientNameText;
    public ChoiceBox<Client> projectClient;

    @Override
    public void initialize(URL url, ResourceBundle rb) {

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
    }

    private void saveWhenReady() {
        if (mode == ProjectMode.CREATING && start_date.getValue() != null && end_date.getValue() != null
                && projectClient.getValue() != null && !ProjectName.getText().isBlank()) {
            insertProjectInfo();
        }
    }

    public void DeleteTaskHandle(ActionEvent event) throws SQLException {
        if(event.getSource() == DeleteTaskButton) {

            SingletonConnexionDB singletonConnexionDB =SingletonConnexionDB.getInstance();
            Connection connection= singletonConnexionDB.getConnection();

            Task selectedItem = tableview.getSelectionModel().getSelectedItem();
            tableview.getItems().remove(selectedItem);

            PreparedStatement st = connection.prepareStatement("DELETE FROM project_task WHERE task_name = '" + selectedItem.getTaskName() + "';");
            st.executeUpdate();

            st.close();
            connection.close();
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
            controller.setRepositories(projectRepository, clientRepository);
            controller.setUserRole(getUserRole());
            controller.setAdminId(getAdminId());
            controller.setEmployeeId(getEmployeeId());
            controller.initializeProjects(getUserRole());
            stage = (Stage) allproject.getScene().getWindow();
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
            controller.setRepositories(projectRepository, clientRepository);
            controller.setUserRole(getUserRole());
            controller.setAdminId(getAdminId());
            controller.openNewProject();
            stage = (Stage) btnProjectDetail.getScene().getWindow();
            stage.setScene(new Scene(root));
            stage.show();
        } catch (IOException | IllegalStateException e) {
            e.printStackTrace();
        }
    }

    public void showGanttChart(ActionEvent event) {
        List<java.util.Date> startDates = new ArrayList<java.util.Date>();
        List<java.util.Date> endDates = new ArrayList<java.util.Date>();
        ArrayList<String> TaskNames = new ArrayList<String>();
        ArrayList<String> TaskColors = new ArrayList<>();
        int count = 0;

        if(event.getSource() == GanttChartButton){

            int projectId = parsePositiveId(getProjectID().getText());
            ProjectRepository.ProjectDates projectDates;
            try {
                projectDates = projectRepository.findDatesById(projectId).orElse(null);
            } catch (IllegalStateException e) {
                showProjectError("Impossible de charger les dates du projet.");
                return;
            }
            if (projectDates == null) {
                showProjectError("Dates du projet introuvables.");
                return;
            }

            try {
                SingletonConnexionDB singletonConnexionDB =SingletonConnexionDB.getInstance();
                Connection connection= singletonConnexionDB.getConnection();

                Statement statement = connection.createStatement();
                String sql = "SELECT task_name,task_start_date,task_end_date,color FROM project_task WHERE id = "+getProjectID().getText();
                ResultSet rs = statement.executeQuery(sql);

                while (rs.next()) {
                    String TaskName = rs.getString("task_name");
                    java.util.Date StartDate =  rs.getDate("task_start_date");
                    java.util.Date EndDate = rs.getDate("task_end_date");
                    String TaskColor = rs.getString("color");

                    TaskColors.add(toRGBCode(Color.valueOf(TaskColor)));
                    TaskNames.add(TaskName);
                    startDates.add(StartDate);
                    endDates.add(EndDate);
                    ++count;
                }
                rs.close();
                statement.close();
            }
            catch (Exception e){
                e.printStackTrace();
            }

            final DateAxis xAxis = new DateAxis();
            final CategoryAxis yAxis = new CategoryAxis();

            final GanttChartController<java.util.Date,String> chart = new GanttChartController<>(xAxis,yAxis);
            xAxis.setLabel("");
            xAxis.setTickLabelFill(Color.DARKRED);
            xAxis.setTickLabelGap(10);
            xAxis.setLowerBound(Date.valueOf(projectDates.startDate()));
            xAxis.setUpperBound(Date.valueOf(projectDates.endDate()));
            xAxis.averageTickGap();
            xAxis.setTickLength(15);
            xAxis.setMaxWidth(1000);
            xAxis.setMinWidth(1000);
            xAxis.setAutoRanging(false);
            xAxis.setTickLabelRotation(90);

            yAxis.setLabel("");
            yAxis.setTickLabelFill(Color.GREEN);
            yAxis.setTickLabelGap(10);
            yAxis.setCategories(FXCollections.observableList(TaskNames));

            chart.setTitle(getProjectName().getText());
            chart.setLegendVisible(false);
            chart.setBlockHeight(50);

            for (int i =0; i<count; i++) {
                double length = xAxis.getDisplayPositionDate(startDates.get(i), endDates.get(i));
                XYChart.Series series = new XYChart.Series();
                series.getData().add(new XYChart.Data(startDates.get(i), TaskNames.get(i), new ExtraData( length, TaskColors.get(i))));
                chart.getData().add(series);
            }

            chart.getStylesheets().add(getClass().getResource("/App/chart/GanttChart.css").toExternalForm());

            Scene scene  = new Scene(chart,1200,600);
            stage = (Stage) GanttChartButton.getScene().getWindow();
            stage.setX(scene.getX()+50);
            stage.setScene(scene);
            stage.show();
        }
    }
    private String toRGBCode(Color color) {
        return String.format( "#%02X%02X%02X",
                (int)( color.getRed() * 255 ),
                (int)( color.getGreen() * 255 ),
                (int)( color.getBlue() * 255 ) );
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
                ? new IntroPageAdmin(projectRepository, clientRepository)
                : new IntroPageEmployee(projectRepository, clientRepository));
        return loader;
    }

    public void userIsEmployee(){
            btnAddTask.setDisable(true);
            DeleteTaskButton.setDisable(true);
            btnProjectDetail.setDisable(true);
            tableview.setEditable(false);
    }
}
