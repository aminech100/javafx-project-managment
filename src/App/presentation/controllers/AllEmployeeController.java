package App.presentation.controllers;

import App.dao.entities.Employee;
import App.dao.repositories.EmployeeRepository;
import App.IntroPageAdmin;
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
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;
import java.util.ResourceBundle;

public class AllEmployeeController implements  Initializable{
    Stage stage;

    private String userRole;
    private int adminId;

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


    public JFXButton homeBackBtn;
    public JFXButton AddEmployeeBtn;
    public JFXButton viewAllEmployee;
    public TableView<Employee> employeeTableView;
    public Label employeeCountLabel;
    public TableColumn<Employee, String> empId;
    public TableColumn<Employee, String> empName;
    public TableColumn<Employee, String> empDept;
    public TableColumn<Employee, String> empDesignation;
    public TableColumn<Employee, String> empEmail;
    public TableColumn<Employee, String> empPhone;

    private EmployeeRepository employeeRepository;

    public void setEmployeeRepository(EmployeeRepository repository) {
        employeeRepository = Objects.requireNonNull(repository);
    }

    public void refreshEmployees() {
        try {
            employeeTableView.getItems().setAll(employeeRepository.findAll());
            employeeCountLabel.setText("Total des employés : " + employeeTableView.getItems().size());
        } catch (IllegalStateException e) {
            employeeCountLabel.setText("Impossible de charger les employés.");
        }
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        empId.setCellValueFactory(new PropertyValueFactory<>("empId"));
        empName.setCellValueFactory(new PropertyValueFactory<>("empName"));
        empDept.setCellValueFactory(new PropertyValueFactory<>("empDept"));
        empDesignation.setCellValueFactory(new PropertyValueFactory<>("empDesignation"));
        empEmail.setCellValueFactory(new PropertyValueFactory<>("empEmail"));
        empPhone.setCellValueFactory(new PropertyValueFactory<>("empPhone"));
        employeeTableView.setEditable(true);
    }

    public void homeBackBtnAction(ActionEvent event) {
        if(event.getSource() == homeBackBtn) {
            FXMLLoader Loader = new FXMLLoader();

            Loader.setLocation(getClass().getResource("../views/intropageadmin.fxml"));

            try {
                Loader.load();
            } catch (IOException | IllegalStateException e) {
                e.printStackTrace();
                return;
            }

            IntroPageAdmin introPageAdmin = Loader.getController();
            introPageAdmin.setAdminId(getAdminId());
            introPageAdmin.setUserRole(getUserRole());
            introPageAdmin.getAdminName(getAdminId());

            Parent p = Loader.getRoot();
            stage = (Stage) homeBackBtn.getScene().getWindow();
            Scene scene = new Scene(p);
            stage.setScene(scene);
            stage.show();
        }
    }

    public void AddEmployeeBtnAction(ActionEvent event) {
        if(event.getSource() == AddEmployeeBtn) {
            FXMLLoader Loader = new FXMLLoader();

            Loader.setLocation(getClass().getResource("../views/AddEmployee.fxml"));

            try {
                Loader.load();
            } catch (IOException | IllegalStateException e) {
                e.printStackTrace();
                return;
            }

            AddEmployeeController addEmpController = Loader.getController();
            addEmpController.setAdminId(getAdminId());
            addEmpController.setUserRole(getUserRole());
            addEmpController.setEmployeeRepository(employeeRepository);
            addEmpController.refreshEmployeeIdPreview();

            Parent p = Loader.getRoot();
            Stage stage = new Stage();
            Scene scene = new Scene(p);
            stage.setScene(scene);
            stage.show();
        }
    }

    public void viewAllEmployeeAction(ActionEvent event) {
    }
}
