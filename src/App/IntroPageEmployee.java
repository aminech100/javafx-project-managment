package App;

import App.services.ProjectManagementFacade;
import java.util.Objects;

import App.dao.repositories.ClientRepository;
import App.dao.repositories.EmployeeRepository;
import App.dao.repositories.mysql.MySqlEmployeeRepository;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.TaskRepository;
import App.dao.repositories.mysql.MySqlTaskRepository;
import App.dao.repositories.mysql.MySqlProjectRepository;
import App.dao.repositories.mysql.MySqlClientRepository;
import java.io.IOException;
import App.dao.SingletonConnexionDB;
import App.presentation.controllers.ProjectSummaryController;
import com.jfoenix.controls.JFXButton;
import javafx.event.ActionEvent;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.stage.Stage;

import java.net.URL;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ResourceBundle;
import App.dao.entities.Project;

public class IntroPageEmployee implements Initializable {

    public JFXButton allProjectsBtn;
    public JFXButton searchProjectBtn;
    public JFXButton logoutBtn;

    private int empId;

    private String UserRole;

    public String getUserRole() {
        return UserRole;
    }

    public void setUserRole(String userRole) {
        UserRole = userRole;
    }

    public int getEmployeeId() {
        return empId;
    }

    public void setEmployeeId(int empId) {
        this.empId = empId;
    }

    public Label nameUser;
    public Label projectCountLabel;
    public TableView<Project> projectTableView;

    public TableColumn<Project,String> projectName;
    public TableColumn<Project,String> projectStartDate;
    public TableColumn<Project,String> projectEndDate;


    private final ProjectManagementFacade facade;
    private final ProjectRepository projectRepository;
    private final ClientRepository projectClients;
    private final TaskRepository taskRepository;
    private final EmployeeRepository employeeRepository;

    public IntroPageEmployee() {
        this(new MySqlProjectRepository(), new MySqlClientRepository(),
                new MySqlTaskRepository(), new MySqlEmployeeRepository());
    }

    public IntroPageEmployee(ProjectRepository projectRepository, ClientRepository projectClients,
                        TaskRepository taskRepository, EmployeeRepository employeeRepository) {
        this(projectRepository, projectClients, taskRepository, employeeRepository,
                new ProjectManagementFacade(projectRepository, employeeRepository, projectClients, taskRepository));
    }

    public IntroPageEmployee(ProjectRepository projectRepository, ClientRepository projectClients,
                          TaskRepository taskRepository, EmployeeRepository employeeRepository,
                          ProjectManagementFacade facade) {
        this.projectRepository = projectRepository;
        this.projectClients = projectClients;
        this.taskRepository = taskRepository;
        this.employeeRepository = employeeRepository;
        this.facade = Objects.requireNonNull(facade);
    }

    private Stage stage;

    public void getProjectTableData() {
        try {
            projectTableView.getItems().setAll(projectRepository.findAssignedForEmployee(getEmployeeId()).stream()
                    .map(project -> new Project(project.name(), project.startDate().toString(), project.endDate().toString()))
                    .toList());
            projectCountLabel.setText("Vous avez " + projectTableView.getItems().size() + " projets en cours");
        } catch (IllegalStateException e) {
            projectCountLabel.setText("Impossible de charger les projets.");
        }
    }
    
    public void getEmployeeName(int id){
        String employeeName = "USER";
        try {
            SingletonConnexionDB singletonConnexionDB =SingletonConnexionDB.getInstance();
            Connection connection= singletonConnexionDB.getConnection();

            Statement statement = connection.createStatement();
            String sql = "SELECT name FROM EMPLOYEE WHERE id="+id;
            ResultSet rs = statement.executeQuery(sql);
            while (rs.next()) {
                employeeName = rs.getString("name");
            }
            nameUser.setText("Bienvenue  " + employeeName + " !");

            statement.close();
            connection.close();
        }
        catch (Exception e){
            e.printStackTrace();
        }
    }

    
    public void getLogoutIcon(){
        Image imageDecline = new Image(getClass().getResourceAsStream("presentation/views/components/icons/log-out.png"));
        ImageView cameraIconView = new ImageView(imageDecline);
        cameraIconView.setFitHeight(18);
        cameraIconView.setFitWidth(18);
        logoutBtn.setGraphic(cameraIconView);
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        projectName.setCellValueFactory(new PropertyValueFactory<>("projectName"));
        projectStartDate.setCellValueFactory(new PropertyValueFactory<>("projectStartDate"));
        projectEndDate.setCellValueFactory(new PropertyValueFactory<>("projectEndDate"));
        projectTableView.setEditable(false);

        getLogoutIcon();
    }
    public JFXButton profileBtn;

    public void ProfileBtnAction(ActionEvent event) throws SQLException {
        if (event.getSource() == profileBtn) {
            FXMLLoader Loader = new FXMLLoader();

            Loader.setLocation(getClass().getResource("presentation/views/employeeprofile.fxml"));

            try {
                Loader.load();
            } catch (Exception e) {
                e.printStackTrace();
            }

            EmployeeProfile empProfile = Loader.getController();
            empProfile.setEmpId(getEmployeeId());
            empProfile.setEmpInfo();
            empProfile.setUserRole(getUserRole());

            Parent p = Loader.getRoot();
            stage = (Stage) profileBtn.getScene().getWindow();
            Scene scene = new Scene(p);
            stage.setScene(scene);
            stage.show();
        }
    }

    public void allProjectsBtnAction(ActionEvent event) {
        if(event.getSource() == allProjectsBtn){
            FXMLLoader Loader = new FXMLLoader();

            Loader.setLocation(getClass().getResource("presentation/views/projectsummary.fxml"));

            try {
                Loader.load();
            } catch (IOException | IllegalStateException e) {
                e.printStackTrace();
                return;
            }

            ProjectSummaryController projectSummaryController = Loader.getController();
            projectSummaryController.setUserRole(getUserRole());
            projectSummaryController.setEmployeeId(getEmployeeId());
            projectSummaryController.setRepositories(projectRepository, projectClients, taskRepository, employeeRepository);
            projectSummaryController.setFacade(facade);
            projectSummaryController.initializeProjects(getUserRole());

            Parent p = Loader.getRoot();
            stage = (Stage) allProjectsBtn.getScene().getWindow();
            Scene scene = new Scene(p);
            stage.setScene(scene);
            stage.show();
        }
    }


    public void logoutBtnAction(ActionEvent event) {
        if(event.getSource() == logoutBtn){
            setEmployeeId(-1);
            setUserRole("");

            FXMLLoader Loader = new FXMLLoader();

            Loader.setLocation(getClass().getResource("presentation/views/loginpage.fxml"));

            try {
                Loader.load();
            } catch (Exception e) {
                e.printStackTrace();
            }

            Parent p = Loader.getRoot();
            stage = (Stage) logoutBtn.getScene().getWindow();
            Scene scene = new Scene(p);
            stage.setScene(scene);
            stage.centerOnScreen();
            stage.show();
        }
    }
}
