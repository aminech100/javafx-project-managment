package App.presentation.controllers;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;
import java.util.ResourceBundle;
import App.IntroPageAdmin;
import App.services.ProjectManagementFacade;
import App.IntroPageEmployee;
import App.dao.repositories.ClientRepository;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.EmployeeRepository;
import App.dao.repositories.TaskRepository;
import App.dao.repositories.ProjectRepository.ProjectSummary;
import com.jfoenix.controls.JFXButton;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class ProjectSummaryController implements Initializable {
    Stage stage;

    @FXML
    private JFXButton btnProjectDetail;
    @FXML
    private Accordion accordion;
    @FXML
    private JFXButton homeBackBtn;
    @FXML
    private JFXButton allproject;

    private String userRole;
    private int employeeId;
    private int adminId;

    public String getUserRole() {
        return userRole;
    }

    public void setUserRole(String userRole) {
        this.userRole = userRole;
    }

    public int getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(int employeeId) {
        this.employeeId = employeeId;
    }

    public int getAdminId() {
        return adminId;
    }

    public void setAdminId(int adminId) {
        this.adminId = adminId;
    }
    private ProjectManagementFacade facade;
    private ProjectRepository projectRepository;
    private ClientRepository clientRepository;
    private TaskRepository taskRepository;
    private EmployeeRepository employeeRepository;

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

    @FXML
    private void allproject(ActionEvent event) {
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
            stage.setScene(new Scene(root));
            stage.show();
        } catch (IOException | IllegalStateException e) {
            e.printStackTrace();
        }
    }

    @FXML
    private void ProjectDetail(ActionEvent event) {
        if (event.getSource() == btnProjectDetail && "ADMIN_AUTH".equals(getUserRole())) {
            openDetail(btnProjectDetail, null);
        }
    }

    public void initializeProjects(String userRole) {
        boolean admin = "ADMIN_AUTH".equals(userRole);
        btnProjectDetail.setDisable(!admin);
        accordion.getPanes().clear();
        try {
            facade.getProjectSummaries(userRole, getEmployeeId()).forEach(this::addProjectPane);
        } catch (IllegalStateException e) {
            TitledPane error = new TitledPane("Impossible de charger les projets.", null);
            error.setCollapsible(false);
            accordion.getPanes().add(error);
        }
    }

    private void addProjectPane(ProjectSummary summary) {
        var project = summary.project();
        JFXButton showProject = new JFXButton("Afficher les détails du projet");
        showProject.setStyle("-fx-background-color: linear-gradient(from 25% 25% to 100% 100%, #7a8d9b, #7a8d9b);");
        VBox content = new VBox(
                new Label("ID: " + project.id()),
                new Label("Client: " + summary.clientName()),
                new Label("Désignation " + project.name()),
                new Label("Début: " + project.startDate()),
                new Label("Fin: " + project.endDate()),
                new Label("Temps estimé: " + project.estimatedDays() + " Days"),
                showProject
        );
        accordion.getPanes().add(new TitledPane(project.name(), content));
        showProject.setOnAction(event -> openDetail(showProject, summary));
    }

    private void openDetail(JFXButton source, ProjectSummary summary) {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("../views/projectdetail.fxml"));
        try {
            Parent root = loader.load();
            ProjectDetailController controller = loader.getController();
            controller.setRepositories(projectRepository, clientRepository, taskRepository, employeeRepository);
            controller.setFacade(facade);
            controller.setUserRole(getUserRole());
            controller.setAdminId(getAdminId());
            controller.setEmployeeId(getEmployeeId());
            if (summary == null) {
                controller.openNewProject();
            } else {
                controller.showExistingProject(summary);
                controller.getTableData();
            }
            stage = (Stage) source.getScene().getWindow();
            stage.setScene(new Scene(root));
            stage.show();
        } catch (IOException | IllegalStateException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void initialize(URL url, ResourceBundle rb) {
    }

    public void homeBackBtnAction(ActionEvent event) {
        if (event.getSource() != homeBackBtn) {
            return;
        }

        boolean admin = "ADMIN_AUTH".equals(getUserRole());
        String view = admin ? "intropageadmin.fxml" : "intropageemployee.fxml";
        FXMLLoader loader = new FXMLLoader(getClass().getResource("../views/" + view));
        loader.setControllerFactory(type -> admin
                ? new IntroPageAdmin(projectRepository, clientRepository, taskRepository, employeeRepository, facade)
                : new IntroPageEmployee(projectRepository, clientRepository, taskRepository, employeeRepository, facade));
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
}
