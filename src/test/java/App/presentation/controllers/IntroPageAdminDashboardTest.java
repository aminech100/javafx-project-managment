package App.presentation.controllers;

import App.IntroPageAdmin;
import App.dao.entities.Client;
import App.dao.entities.Employee;
import App.dao.repositories.ClientRepository;
import App.dao.repositories.EmployeeRepository;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.TaskRepository;
import App.dao.repositories.ProjectRepository.ProjectOverview;
import javafx.fxml.FXMLLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static App.presentation.controllers.JavaFxTestSupport.onJavaFxThread;
import static org.junit.jupiter.api.Assertions.*;

class IntroPageAdminDashboardTest {
    private static final LocalDate DATE = LocalDate.of(2026, 12, 1);

    @Test
    void fxmlInitializationLoadsInjectedRepositoriesAndPreservesTableValuesAndCounts() throws Exception {
        onJavaFxThread(() -> {
            var fixture = new Fixture();

            IntroPageAdmin dashboard = load(fixture);

            assertEquals("Active project", dashboard.projectTableView.getItems().get(0).getProjectName());
            assertEquals(DATE.toString(), dashboard.projectStartDate.getCellData(0));
            assertEquals(DATE.plusDays(2).toString(), dashboard.projectEndDate.getCellData(0));
            assertEquals(fixture.employees, dashboard.employeeTableView.getItems());
            assertEquals(fixture.clients, dashboard.clientTableView.getItems());
            assertEquals("12", dashboard.employeeId.getCellData(0));
            assertEquals("Employee", dashboard.employeeName.getCellData(0));
            assertEquals("Developer", dashboard.employeeDesignation.getCellData(0));
            assertEquals("5", dashboard.clientId.getCellData(0));
            assertEquals("Client", dashboard.clientName.getCellData(0));
            assertEquals("Contact", dashboard.contactPerson.getCellData(0));
            assertCounts(dashboard, "Vous avez 1 projets", "1", "1");
            assertFalse(dashboard.projectTableView.isEditable());
            assertFalse(dashboard.employeeTableView.isEditable());
            assertFalse(dashboard.clientTableView.isEditable());
            assertEquals(List.of(Section.PROJECTS, Section.EMPLOYEES, Section.CLIENTS), fixture.reads);
        });
    }

    @Test
    void emptyResultsDisplayZeroCounts() throws Exception {
        onJavaFxThread(() -> {
            var fixture = new Fixture();
            fixture.projects = List.of();
            fixture.employees = List.of();
            fixture.clients = List.of();

            IntroPageAdmin dashboard = load(fixture);

            assertTrue(dashboard.projectTableView.getItems().isEmpty());
            assertTrue(dashboard.employeeTableView.getItems().isEmpty());
            assertTrue(dashboard.clientTableView.getItems().isEmpty());
            assertCounts(dashboard, "Vous avez 0 projets", "0", "0");
        });
    }

    @ParameterizedTest
    @EnumSource(Section.class)
    void sectionFailurePreservesExistingMessagesAndAllowsOtherSectionsToLoad(Section failedSection)
            throws Exception {
        onJavaFxThread(() -> {
            var fixture = new Fixture();
            fixture.failures.add(failedSection);

            IntroPageAdmin dashboard = load(fixture);

            assertEquals(failedSection == Section.PROJECTS ? List.of() : List.of("Active project"),
                    dashboard.projectTableView.getItems().stream().map(project -> project.getProjectName()).toList());
            assertEquals(failedSection == Section.EMPLOYEES ? List.of() : fixture.employees,
                    dashboard.employeeTableView.getItems());
            assertEquals(failedSection == Section.CLIENTS ? List.of() : fixture.clients,
                    dashboard.clientTableView.getItems());
            assertCounts(dashboard,
                    failedSection == Section.PROJECTS ? "Impossible de charger les projets." : "Vous avez 1 projets",
                    failedSection == Section.EMPLOYEES ? "Indisponible" : "1",
                    failedSection == Section.CLIENTS ? "0" : "1");
            assertEquals(List.of(Section.PROJECTS, Section.EMPLOYEES, Section.CLIENTS), fixture.reads);
        });
    }

    @Test
    void fxmlStillLoadsWhenAllThreeRepositoriesFail() throws Exception {
        onJavaFxThread(() -> {
            var fixture = new Fixture();
            fixture.failures.addAll(EnumSet.allOf(Section.class));

            IntroPageAdmin dashboard = load(fixture);

            assertTrue(dashboard.projectTableView.getItems().isEmpty());
            assertTrue(dashboard.employeeTableView.getItems().isEmpty());
            assertTrue(dashboard.clientTableView.getItems().isEmpty());
            assertCounts(dashboard, "Impossible de charger les projets.", "Indisponible", "0");
            assertEquals(3, fixture.reads.size());
        });
    }

    private static IntroPageAdmin load(Fixture fixture) throws Exception {
        FXMLLoader loader = new FXMLLoader(IntroPageAdminDashboardTest.class.getResource("../views/intropageadmin.fxml"));
        loader.setControllerFactory(type -> new IntroPageAdmin(fixture.projectRepository, fixture.clientRepository,
                TaskScreensTest.TASKS, fixture.employeeRepository));
        loader.load();
        return loader.getController();
    }

    private static void assertCounts(IntroPageAdmin dashboard, String projects, String employees, String clients) {
        assertEquals(projects, dashboard.projectCountLabel.getText());
        assertEquals(employees, dashboard.employeeCountLabel.getText());
        assertEquals(clients, dashboard.clientCountLabel.getText());
    }

    enum Section { PROJECTS, EMPLOYEES, CLIENTS }

    private static final class Fixture {
        List<ProjectOverview> projects = List.of(new ProjectOverview(7, "Active project", DATE, DATE.plusDays(2), 3));
        List<Employee> employees = List.of(new Employee("12", "Employee", "Developer"));
        List<Client> clients = List.of(new Client("5", "Client", "Contact"));
        final EnumSet<Section> failures = EnumSet.noneOf(Section.class);
        final List<Section> reads = new ArrayList<>();

        final ProjectRepository projectRepository = new ProjectRepository() {
            @Override public List<ProjectOverview> findActiveForAdmin() { return read(Section.PROJECTS, projects); }
            @Override public List<ProjectOverview> findAssignedForEmployee(int id) { throw unexpected(); }
            @Override public List<ProjectSummary> findAllSummariesForAdmin() { throw unexpected(); }
            @Override public List<ProjectSummary> findSummariesForEmployee(int id) { throw unexpected(); }
            @Override public Optional<ProjectDates> findDatesById(int id) { throw unexpected(); }
            @Override public int suggestNextId() { throw unexpected(); }
            @Override public CreationResult addWithTasks(NewProject project, List<TaskRepository.NewTask> tasks) {
                throw new AssertionError("Unexpected aggregate creation");
            }
            @Override public void add(NewProject project) { throw unexpected(); }
        };

        final EmployeeRepository employeeRepository = new EmployeeRepository() {
            @Override public List<Employee> findAll() { return read(Section.EMPLOYEES, employees); }
            @Override public int suggestNextId() { throw unexpected(); }
            @Override public void add(Employee employee, String gender, String username, String password) {
                throw unexpected();
            }
        };

        final ClientRepository clientRepository = new ClientRepository() {
            @Override public List<Client> findAll() { return read(Section.CLIENTS, clients); }
            @Override public int suggestNextId() { throw unexpected(); }
            @Override public void add(Client client) { throw unexpected(); }
        };

        private <T> List<T> read(Section section, List<T> rows) {
            reads.add(section);
            if (failures.contains(section)) {
                throw new IllegalStateException("Simulated " + section + " failure");
            }
            return rows;
        }

        private AssertionError unexpected() {
            return new AssertionError("Dashboard called an unrelated repository operation");
        }
    }
}
