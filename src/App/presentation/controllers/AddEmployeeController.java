package App.presentation.controllers;


import App.Alertbox;
import App.dao.entities.Employee;
import App.dao.repositories.EmployeeRepository;

import com.jfoenix.controls.JFXComboBox;
import com.jfoenix.controls.JFXPasswordField;
import com.jfoenix.controls.JFXTextField;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.event.ActionEvent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.stage.Stage;

import java.net.URL;
import java.util.Objects;
import java.util.ResourceBundle;

public class AddEmployeeController implements Initializable {

    private int adminId;

    public int getAdminId() {
        return adminId;
    }

    public void setAdminId(int adminId) {
        this.adminId = adminId;
    }

    public String getUserRole() {
        return userRole;
    }

    public void setUserRole(String userRole) {
        this.userRole = userRole;
    }

    private String userRole;

    public JFXTextField getEmployee_name() {
        return employee_name;
    }

    public JFXTextField getEmployee_username() {
        return  employee_username;
    }

    public JFXPasswordField getEmployee_password() {
        return employee_password;
    }

    public JFXTextField getEmployee_email() {
        return employee_email;
    }

    public JFXTextField getEmployee_contact() {
        return employee_contact;
    }

    public JFXTextField getEmployee_designation() {
        return employee_designation;
    }

    public JFXTextField getEmployee_department() {
        return employee_department;
    }


    @FXML
    private Button AddEmployeeButton;
    @FXML
    private JFXTextField employee_username;
    @FXML
    private JFXPasswordField employee_password;
    @FXML
    private JFXTextField employee_name;
    @FXML
    private JFXTextField employee_email;
    @FXML
    private JFXTextField employee_contact;
    @FXML
    private JFXTextField employee_designation;
    @FXML
    private JFXTextField employee_department;
    @FXML
    private JFXComboBox<String> boxEmpGender;
    @FXML
    private JFXTextField employee_id;
    private EmployeeRepository employeeRepository;

    public Label errorMsg;

    public void setEmployeeRepository(EmployeeRepository repository) {
        employeeRepository = Objects.requireNonNull(repository);
    }

    public void refreshEmployeeIdPreview() {
        try {
            employee_id.setText(Integer.toString(employeeRepository.suggestNextId()));
            employee_id.setPromptText("");
        } catch (IllegalStateException e) {
            employee_id.clear();
            employee_id.setPromptText("Identifiant estimé indisponible");
        }
    }

    @FXML
    private void AddEmployee(ActionEvent event) {
        insertEmployee();
    }

    private void insertEmployee() {
        String name = employee_name.getText();
        String department = employee_department.getText();
        String designation = employee_designation.getText();
        String contact = employee_contact.getText();
        String email = employee_email.getText();
        String gender = boxEmpGender.getValue();
        String username = employee_username.getText();
        String password = employee_password.getText();

        if (isBlank(name) || isBlank(department) || isBlank(designation)
                || isBlank(contact) || isBlank(email) || isBlank(gender)
                || isBlank(username) || isBlank(password)) {
            errorMsg.setText("Veuillez remplir tous les champs correctement.");
            return;
        }

        Employee employee = new Employee("", name, department, designation, contact, email);
        try {
            employeeRepository.add(employee, gender, username, password);
        } catch (IllegalStateException e) {
            errorMsg.setText("Impossible d'ajouter l'employé.");
            return;
        }

        String title = "Masculin".equals(gender) ? "M. " : "Mme. ";
        Alertbox.display("Confirmation", title + name + " a été ajouté avec succès.");
        Stage stage = (Stage) AddEmployeeButton.getScene().getWindow();
        stage.close();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        boxEmpGender.getItems().addAll("Masculin", "Féminin");
    }
}
