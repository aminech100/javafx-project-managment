package App.services;

import App.dao.entities.Client;
import App.dao.entities.Employee;
import App.dao.repositories.ClientRepository;
import App.dao.repositories.EmployeeRepository;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.ProjectRepository.ProjectOverview;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ProjectManagementFacadeTest {
    private static final LocalDate DATE = LocalDate.of(2026, 12, 1);

    @Test
    void loadsDashboardThroughTheThreeRepositoryInterfaces() {
        var fixture = new Fixture();

        var overview = fixture.facade.getDashboardOverview();

        assertEquals(fixture.projects, overview.projects().orElseThrow());
        assertEquals(fixture.employees, overview.employees().orElseThrow());
        assertEquals(fixture.clients, overview.clients().orElseThrow());
        assertEquals(List.of(Section.PROJECTS, Section.EMPLOYEES, Section.CLIENTS), fixture.reads);
    }

    @Test
    void emptyResultsAreSuccessfulSections() {
        var fixture = new Fixture();
        fixture.projects = List.of();
        fixture.employees = List.of();
        fixture.clients = List.of();

        var overview = fixture.facade.getDashboardOverview();

        assertEquals(Optional.of(List.of()), overview.projects());
        assertEquals(Optional.of(List.of()), overview.employees());
        assertEquals(Optional.of(List.of()), overview.clients());
    }

    @ParameterizedTest
    @EnumSource(Section.class)
    void oneFailedSectionDoesNotPreventLoadingTheOtherSections(Section failedSection) {
        var fixture = new Fixture();
        fixture.failures.add(failedSection);

        var overview = fixture.facade.getDashboardOverview();

        assertEquals(failedSection != Section.PROJECTS, overview.projects().isPresent());
        assertEquals(failedSection != Section.EMPLOYEES, overview.employees().isPresent());
        assertEquals(failedSection != Section.CLIENTS, overview.clients().isPresent());
        overview.projects().ifPresent(rows -> assertEquals(fixture.projects, rows));
        overview.employees().ifPresent(rows -> assertEquals(fixture.employees, rows));
        overview.clients().ifPresent(rows -> assertEquals(fixture.clients, rows));
        assertEquals(List.of(Section.PROJECTS, Section.EMPLOYEES, Section.CLIENTS), fixture.reads);
    }

    @Test
    void allFailedSectionsAreReportedIndependently() {
        var fixture = new Fixture();
        fixture.failures.addAll(EnumSet.allOf(Section.class));

        var overview = fixture.facade.getDashboardOverview();

        assertTrue(overview.projects().isEmpty());
        assertTrue(overview.employees().isEmpty());
        assertTrue(overview.clients().isEmpty());
        assertEquals(3, fixture.reads.size());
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

        final ProjectManagementFacade facade =
                new ProjectManagementFacade(projectRepository, employeeRepository, clientRepository);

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
