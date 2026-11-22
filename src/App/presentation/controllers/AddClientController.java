package App.presentation.controllers;

import App.IntroPageAdmin;
import App.dao.entities.Client;
import App.dao.repositories.ClientRepository;
import com.jfoenix.controls.JFXButton;
import com.jfoenix.controls.JFXTextField;
import javafx.event.ActionEvent;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;
import java.util.ResourceBundle;

public class AddClientController implements Initializable {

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
    public JFXButton AddClientBtn;
    public JFXButton viewAllClient;
    public JFXButton addNewClientBtn;
    public JFXTextField clientIdField;
    public JFXTextField addressField;
    public JFXTextField phoneField;
    public JFXTextField clientNameField;
    public JFXTextField contactPersonField;
    public Label confirmationMsg;

    private ClientRepository clientRepository;

    public void setClientRepository(ClientRepository repository) {
        this.clientRepository = Objects.requireNonNull(repository);
    }

    public void refreshClientIdPreview() {
        try {
            clientIdField.setText(String.valueOf(clientRepository.suggestNextId()));
            clientIdField.setPromptText("");
        } catch (IllegalStateException e) {
            clientIdField.clear();
            clientIdField.setPromptText("Identifiant estimé indisponible");
        }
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

    public void AddClientBtnAction(ActionEvent event) {
    }

    public void viewAllClientAction(ActionEvent event) {
        if(event.getSource() == viewAllClient){
            FXMLLoader Loader = new FXMLLoader();

            Loader.setLocation(getClass().getResource("../views/allclient.fxml"));

            try {
                Loader.load();
            } catch (IOException | IllegalStateException e) {
                e.printStackTrace();
                return;
            }

            AllClientController allClientController = Loader.getController();
            allClientController.setUserRole(getUserRole());
            allClientController.setAdminId(getAdminId());
            allClientController.setClientRepository(clientRepository);
            allClientController.refreshClients();

            Parent p = Loader.getRoot();
            stage = (Stage) viewAllClient.getScene().getWindow();
            Scene scene = new Scene(p);
            stage.setScene(scene);
            stage.show();
        }

    }

    public void addNewClientAction(ActionEvent event) {
        if (event.getSource() != addNewClientBtn) {
            return;
        }

        String clientName = clientNameField.getText();
        String contactPerson = contactPersonField.getText();
        String phone = phoneField.getText();
        String address = addressField.getText();

        if (clientName == null || clientName.trim().isEmpty()
                || contactPerson == null || contactPerson.trim().isEmpty()
                || phone == null || phone.trim().isEmpty()
                || address == null || address.trim().isEmpty()) {

            confirmationMsg.setStyle("");
            confirmationMsg.setText(
                    "Veuillez remplir le formulaire correctement."
            );
            return;
        }

        Client client = new Client(
                "", clientName, contactPerson, phone, address
        );

        try {
            clientRepository.add(client);
        } catch (IllegalStateException e) {
            confirmationMsg.setStyle("");
            confirmationMsg.setText("Impossible d'ajouter le client.");
            return;
        }

        confirmationMsg.setStyle("-fx-text-fill: #24bb71");
        confirmationMsg.setText(
                "Le client " + clientName + " est ajouté avec succès."
        );
        refreshClientIdPreview();
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        clientIdField.setEditable(false);
    }
}
