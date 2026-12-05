package App.presentation.controllers;

import java.io.IOException;
import java.net.URL;
import java.sql.SQLException;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.ResourceBundle;
import App.dao.SingletonConnexionDB;
import App.dao.auth.AuthenticationRepository;
import App.dao.auth.AuthenticationRepository.Role;
import App.IntroPageEmployee;
import App.IntroPageAdmin;
import com.jfoenix.controls.JFXPasswordField;
import com.jfoenix.controls.JFXRadioButton;
import com.jfoenix.controls.JFXTextField;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.stage.Stage;

public class LoginController implements Initializable {
    private final AuthenticationRepository authentication;

    public LoginController() {
        this(new AuthenticationRepository(SingletonConnexionDB.getInstance()::getConnection));
    }

    LoginController(AuthenticationRepository authentication) {
        this.authentication = Objects.requireNonNull(authentication);
    }

    @FXML
    private Button loginbutton;
    @FXML
    private JFXTextField username;
    @FXML
    private JFXPasswordField password;
    @FXML
    private Label isConnected;

    public JFXRadioButton adminToggle;
    public JFXRadioButton employeeToggle;

    public int getEmployeeId() {
        return EmployeeId;
    }

    public void setEmployeeId(int employeeId) {
        EmployeeId = employeeId;
    }

    private int EmployeeId;

    public String userRole;

    public String getUserRole() {
        return userRole;
    }

    @FXML
    private void Login(ActionEvent actionEvent) {
        isConnected.setText("");
        if (employeeToggle.isSelected() == adminToggle.isSelected()) {
            isConnected.setText("Êtes-vous un responsable ou un employé?");
            return;
        }
        if (username.getText() == null || username.getText().isBlank()
                || password.getText() == null || password.getText().isBlank()) {
            isConnected.setText("Veuillez saisir votre nom d'utilisateur et votre mot de passe.");
            return;
        }
        Role role = adminToggle.isSelected() ? Role.ADMIN_AUTH : Role.EMPLOYEE_AUTH;
        userRole = role.name();
        OptionalInt id;
        try {
            id = authentication.authenticate(role, username.getText(), password.getText());
        } catch (SQLException | IllegalStateException e) {
            isConnected.setText("Connexion à la base de données impossible. Réessayez plus tard.");
            return;
        }
        if (id.isEmpty()) {
            isConnected.setText("Nom d'utilisateur ou mot de passe incorrect ! Réessayez");
            return;
        }
        try {
            openDashboard(role, id.getAsInt());
        } catch (IOException | RuntimeException e) {
            isConnected.setText("Impossible d'ouvrir votre espace. Réessayez plus tard.");
        }
    }

    private void openDashboard(Role role, int id) throws IOException {
        String view = role == Role.ADMIN_AUTH ? "intropageadmin.fxml" : "intropageemployee.fxml";
        FXMLLoader loader = new FXMLLoader(getClass().getResource("../views/" + view));
        Parent root = loader.load();
        if (role == Role.ADMIN_AUTH) {
            IntroPageAdmin admin = loader.getController();
            admin.setAdminId(id);
            admin.setUserRole(userRole);
            admin.getAdminName(id);
        } else {
            IntroPageEmployee employee = loader.getController();
            employee.setEmployeeId(id);
            employee.setUserRole(userRole);
            employee.getEmployeeName(id);
            employee.getProjectTableData();
            setEmployeeId(id);
        }
        Stage stage = (Stage) adminToggle.getScene().getWindow();
        stage.setScene(new Scene(root));
        stage.centerOnScreen();
        stage.show();
    }

    @Override
    public void initialize(URL url, ResourceBundle rb) {
    }

    public void adminToggleOnAction(ActionEvent event) {
        if (adminToggle.isSelected()) {
            employeeToggle.setSelected(false);
            userRole = "ADMIN_AUTH";
        }
    }

    public void employeeToggleOnAction(ActionEvent event) {
        if (employeeToggle.isSelected()) {
            adminToggle.setSelected(false);
            userRole = "EMPLOYEE_AUTH";
        }
    }
}
