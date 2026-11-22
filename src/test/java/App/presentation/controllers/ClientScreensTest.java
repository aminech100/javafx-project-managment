package App.presentation.controllers;

import App.dao.entities.Client;
import App.dao.repositories.ClientRepository;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ClientScreensTest {
    @BeforeAll
    static void startJavaFx() throws InterruptedException {
        CountDownLatch ready = new CountDownLatch(1);
        Platform.startup(() -> {
            Platform.setImplicitExit(false);
            ready.countDown();
        });
        assertTrue(ready.await(15, TimeUnit.SECONDS), "JavaFX did not start");
    }

    @Test
    void keepsRepositoryWhenNavigatingBetweenClientScreens() throws Exception {
        onJavaFxThread(() -> {
            InMemoryClientRepository repository = new InMemoryClientRepository();
            repository.add(new Client("1", "Existing client", "Contact", "123", "Address"));
            FXMLLoader loader = loadScreen("allclient");
            AllClientController list = loader.getController();
            list.setClientRepository(repository);
            assertTrue(list.clientTableView.getItems().isEmpty());
            list.refreshClients();
            assertEquals("Total des clients : 1", list.clientCountLabel.getText());

            Stage stage = new Stage();
            try {
                stage.setScene(new Scene(loader.getRoot()));
                list.AddClientBtnAction(new ActionEvent(list.AddClientBtn, list.AddClientBtn));
                Parent addScreen = stage.getScene().getRoot();
                TextField preview = (TextField) addScreen.lookup("#clientIdField");
                assertEquals("2", preview.getText());
                ((ButtonBase) addScreen.lookup("#viewAllClient")).fire();
                Label count = (Label) stage.getScene().getRoot().lookup("#clientCountLabel");
                assertNotNull(count);
                assertEquals("Total des clients : 1", count.getText());
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void keepsSaveConfirmationWhenIdPreviewFails() throws Exception {
        onJavaFxThread(() -> {
            InMemoryClientRepository repository = new InMemoryClientRepository();
            AddClientController form = loadScreen("addclient").getController();
            form.setClientRepository(repository);
            form.refreshClientIdPreview();
            assertEquals("1", form.clientIdField.getText());
            assertFalse(form.clientIdField.isEditable());

            ActionEvent submit = new ActionEvent(form.addNewClientBtn, form.addNewClientBtn);
            form.addNewClientAction(submit);
            assertTrue(repository.findAll().isEmpty());

            form.clientNameField.setText("New client");
            form.contactPersonField.setText("Contact");
            form.phoneField.setText("123");
            form.addressField.setText("Address");
            repository.previewUnavailable = true;
            form.addNewClientAction(submit);

            assertEquals(1, repository.findAll().size());
            assertEquals("New client", repository.findAll().get(0).getClientName());
            assertEquals("Le client New client est ajouté avec succès.", form.confirmationMsg.getText());
            assertEquals("", form.clientIdField.getText());
            assertFalse(form.clientIdField.getPromptText().isEmpty());
        });
    }

    @Test
    void reportsListFailureWithoutClearingLoadedClients() throws Exception {
        onJavaFxThread(() -> {
            InMemoryClientRepository repository = new InMemoryClientRepository();
            repository.add(new Client("1", "Existing client", "Contact", "123", "Address"));
            AllClientController list = loadScreen("allclient").getController();
            list.setClientRepository(repository);
            list.refreshClients();

            repository.listUnavailable = true;
            list.refreshClients();

            assertEquals(1, list.clientTableView.getItems().size());
            assertEquals("Impossible de charger les clients.", list.clientCountLabel.getText());
        });
    }

    private static FXMLLoader loadScreen(String name) throws Exception {
        FXMLLoader loader = new FXMLLoader(ClientScreensTest.class.getResource("../views/" + name + ".fxml"));
        loader.load();
        return loader;
    }

    private static void onJavaFxThread(ThrowingAction action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    @FunctionalInterface
    private interface ThrowingAction {
        void run() throws Exception;
    }

    private static final class InMemoryClientRepository implements ClientRepository {
        private final List<Client> clients = new ArrayList<>();
        private boolean previewUnavailable;
        private boolean listUnavailable;

        @Override
        public List<Client> findAll() {
            if (listUnavailable) {
                throw new IllegalStateException("List unavailable");
            }
            return List.copyOf(clients);
        }

        @Override
        public void add(Client client) {
            clients.add(client);
        }

        @Override
        public int suggestNextId() {
            if (previewUnavailable) {
                throw new IllegalStateException("Preview unavailable");
            }
            return clients.size() + 1;
        }
    }
}
