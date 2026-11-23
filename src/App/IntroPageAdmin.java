package App;

import App.dao.repositories.ClientRepository;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.TaskRepository;
import App.dao.repositories.mysql.MySqlTaskRepository;
import App.dao.repositories.mysql.MySqlProjectRepository;
import App.dao.repositories.EmployeeRepository;
import App.dao.repositories.mysql.MySqlClientRepository;
import App.dao.repositories.mysql.MySqlEmployeeRepository;
import App.dao.entities.Project;
import App.presentation.controllers.AddEmployeeController;
import App.presentation.controllers.AllEmployeeController;
import App.presentation.controllers.AddClientController;
import App.presentation.controllers.AllClientController;
import App.dao.*;
import App.dao.entities.Employee;
import App.dao.entities.Client;
import App.presentation.controllers.ProjectDetailController;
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

import java.io.IOException;
import java.net.URL;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ResourceBundle;

public class IntroPageAdmin implements Initializable {

    public JFXButton allProjectsBtn;
    public JFXButton addNewProjectBtn;
    public JFXButton searchProjectBtn;
    public JFXButton addClient;
    public JFXButton allClientBtn;
    public Label clientCountLabel;
    public JFXButton logoutBtn;
    public JFXButton addEmployeeBtn;
    public JFXButton allEmployeeBtn;

    private int adminId;

    private String UserRole;

    public String getUserRole() {
        return UserRole;
    }

    public void setUserRole(String userRole) {
        UserRole = userRole;
    }

    public int getAdminId() {
        return adminId;
    }

    public void setAdminId(int adminId) {
        this.adminId = adminId;
    }

    public Label nameUser;
    public Label projectCountLabel;
    public Label employeeCountLabel;
    public TableView<Project> projectTableView;
    public TableView<Employee> employeeTableView;
    public TableView<Client> clientTableView;


    public TableColumn<Project,String> projectName;
    public TableColumn<Project,String> projectStartDate;
    public TableColumn<Project,String> projectEndDate;

    public TableColumn<Employee,String> employeeId;
    public TableColumn<Employee, String> employeeName;
    public TableColumn<Employee, String> employeeDesignation;

    public TableColumn<Client, String> clientId;
    public TableColumn<Client, String> clientName;
    public TableColumn<Client, String> contactPerson;


    private int clientCount;
    private final ProjectRepository projectRepository;
    private final ClientRepository projectClients;
    private final TaskRepository taskRepository;

    public IntroPageAdmin() {
        this(new MySqlProjectRepository(), new MySqlClientRepository(),
                new MySqlTaskRepository(), new MySqlEmployeeRepository());
    }

    public IntroPageAdmin(ProjectRepository projectRepository, ClientRepository projectClients,
                        TaskRepository taskRepository, EmployeeRepository employeeRepository) {
        this.projectRepository = projectRepository;
        this.projectClients = projectClients;
        this.taskRepository = taskRepository;
        this.employeeRepository = employeeRepository;
    }
    private final EmployeeRepository employeeRepository;

    private Stage stage;

    private void getProjectTableData() {
        try {
            projectTableView.getItems().setAll(projectRepository.findActiveForAdmin().stream()
                    .map(project -> new Project(project.name(), project.startDate().toString(), project.endDate().toString()))
                    .toList());
            projectCountLabel.setText("Vous avez " + projectTableView.getItems().size() + " projets");
        } catch (IllegalStateException e) {
            projectCountLabel.setText("Impossible de charger les projets.");
        }
    }
    
    public void getAdminName(int id){
        String adminName = "ADMIN";
        try {
            SingletonConnexionDB singletonConnexionDB =SingletonConnexionDB.getInstance();
            Connection connection= singletonConnexionDB.getConnection();

            Statement statement = connection.createStatement();
            String sql = "SELECT name FROM ADMIN WHERE id="+id;
            ResultSet rs = statement.executeQuery(sql);
            while (rs.next()) {
                adminName = rs.getString("name");
            }
            nameUser.setText("Bienvenue " + adminName + " !");

            statement.close();
            connection.close();
        }
        catch (Exception e){
            e.printStackTrace();
        }
    }

    private void getEmployeeTableData() {
        try {
            employeeTableView.getItems().setAll(employeeRepository.findAll());
            employeeCountLabel.setText(String.valueOf(employeeTableView.getItems().size()));
        } catch (IllegalStateException e) {
            employeeCountLabel.setText("Indisponible");
        }
    }

    private void getClientTableData(){
        clientTableView.getItems().clear();
        clientCount = 0;

        try {
            SingletonConnexionDB singletonConnexionDB =SingletonConnexionDB.getInstance();
            Connection connection= singletonConnexionDB.getConnection();

            Statement statement = connection.createStatement();
            String sql = "SELECT id, name, contact_person FROM CLIENT";
            ResultSet rs = statement.executeQuery(sql);
            while (rs.next()) {
                clientCount++;
                int id = rs.getInt("id");
                String clientName = rs.getString("name");
                String contactPerson = rs.getString("contact_person");

                String clientId = String.valueOf(id);

                Client singleClient = new Client(clientId,clientName,contactPerson);
                clientTableView.getItems().add(singleClient);
            }

            statement.close();
            connection.close();
        }
        catch (Exception e){
            e.printStackTrace();
        }

        clientCountLabel.setText(String.valueOf(clientCount));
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

        employeeId.setCellValueFactory(new PropertyValueFactory<>("employeeId"));
        employeeName.setCellValueFactory(new PropertyValueFactory<>("employeeName"));
        employeeDesignation.setCellValueFactory(new PropertyValueFactory<>("designation"));
        employeeTableView.setEditable(false);

        clientId.setCellValueFactory(new PropertyValueFactory<>("clientId"));
        clientName.setCellValueFactory(new PropertyValueFactory<>("clientName"));
        contactPerson.setCellValueFactory(new PropertyValueFactory<>("contactPerson"));
        clientTableView.setEditable(false);

        getLogoutIcon();
        
        getProjectTableData();

        getEmployeeTableData();
        
        getClientTableData();
    }

    public JFXButton profileBtn;

    public void ProfileBtnAction(ActionEvent event) throws SQLException {
        if(event.getSource() == profileBtn){
            FXMLLoader Loader = new FXMLLoader();

            Loader.setLocation(getClass().getResource("presentation/views/AdminProfile.fxml"));

            try {
                Loader.load();
            } catch (Exception e) {
                e.printStackTrace();
            }

            AdminProfile adminProfile = Loader.getController();
            adminProfile.setAdminId(getAdminId());
            adminProfile.setAdminInfo();
            adminProfile.setUserRole(getUserRole());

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
            projectSummaryController.setAdminId(getAdminId());
            projectSummaryController.setRepositories(projectRepository, projectClients, taskRepository, employeeRepository);
            projectSummaryController.initializeProjects(getUserRole());

            Parent p = Loader.getRoot();
            stage = (Stage) allProjectsBtn.getScene().getWindow();
            Scene scene = new Scene(p);
            stage.setScene(scene);
            stage.show();
        }
    }

    public void addNewProjectBtnAction(ActionEvent event) {
        if(event.getSource() == addNewProjectBtn) {

            FXMLLoader Loader = new FXMLLoader();

            Loader.setLocation(getClass().getResource("presentation/views/projectdetail.fxml"));

            try {
                Loader.load();
            } catch (IOException | IllegalStateException e) {
                e.printStackTrace();
                return;
            }

            ProjectDetailController projectDetailController = Loader.getController();
            projectDetailController.setUserRole(getUserRole());
            projectDetailController.setAdminId(getAdminId());
            projectDetailController.setRepositories(projectRepository, projectClients, taskRepository, employeeRepository);
            projectDetailController.openNewProject();

            Parent p = Loader.getRoot();
            stage = (Stage) addNewProjectBtn.getScene().getWindow();
            Scene scene = new Scene(p);
            stage.setScene(scene);
            stage.show();
        }
    }


    public void allEmployeeBtnAction(ActionEvent event) {
        if(event.getSource() == allEmployeeBtn){
            FXMLLoader Loader = new FXMLLoader();

            Loader.setLocation(getClass().getResource("presentation/views/allemployee.fxml"));

            try {
                Loader.load();
            } catch (IOException | IllegalStateException e) {
                e.printStackTrace();
                return;
            }

            AllEmployeeController allEmpController = Loader.getController();
            allEmpController.setUserRole(getUserRole());
            allEmpController.setAdminId(getAdminId());
            allEmpController.setEmployeeRepository(employeeRepository);
            allEmpController.refreshEmployees();

            Parent p = Loader.getRoot();
            stage = (Stage) allEmployeeBtn.getScene().getWindow();
            Scene scene = new Scene(p);
            stage.setScene(scene);
            stage.show();
        }
    }

    public void addEmployeeBtnAction(ActionEvent event) {
        if (event.getSource() == addEmployeeBtn) {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("presentation/views/AddEmployee.fxml"));
            Parent root;
            try {
                root = loader.load();
            } catch (IOException | IllegalStateException e) {
                e.printStackTrace();
                return;
            }

            AddEmployeeController controller = loader.getController();
            controller.setAdminId(getAdminId());
            controller.setUserRole(getUserRole());
            controller.setEmployeeRepository(employeeRepository);
            controller.refreshEmployeeIdPreview();

            Stage addEmployeeStage = new Stage();
            addEmployeeStage.setScene(new Scene(root));
            addEmployeeStage.showAndWait();
        }
    }

    public void addClientBtnAction(ActionEvent event) {
        if(event.getSource() == addClient){
            FXMLLoader Loader = new FXMLLoader();

            Loader.setLocation(getClass().getResource("presentation/views/addclient.fxml"));

            try {
                Loader.load();
            } catch (IOException | IllegalStateException e) {
                e.printStackTrace();
                return;
            }

            AddClientController addClientController = Loader.getController();
            addClientController.setUserRole(getUserRole());
            addClientController.setAdminId(getAdminId());
            addClientController.setClientRepository(
                    new MySqlClientRepository()
            );
            addClientController.refreshClientIdPreview();

            Parent p = Loader.getRoot();
            stage = (Stage) addClient.getScene().getWindow();
            Scene scene = new Scene(p);
            stage.setScene(scene);
            stage.show();
        }
    }

    public void allClientBtnAction(ActionEvent event) {
        if(event.getSource() == allClientBtn){
            FXMLLoader Loader = new FXMLLoader();

            Loader.setLocation(getClass().getResource("presentation/views/allclient.fxml"));

            try {
                Loader.load();
            } catch (IOException | IllegalStateException e) {
                e.printStackTrace();
                return;
            }

            AllClientController allClientController = Loader.getController();
            allClientController.setUserRole(getUserRole());
            allClientController.setAdminId(getAdminId());
            allClientController.setClientRepository(new MySqlClientRepository());
            allClientController.refreshClients();

            Parent p = Loader.getRoot();
            stage = (Stage) allClientBtn.getScene().getWindow();
            Scene scene = new Scene(p);
            stage.setScene(scene);
            stage.show();
        }
    }

    public void logoutBtnAction(ActionEvent event) {
        if(event.getSource() == logoutBtn){
            setAdminId(-1);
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
