package App.services;

import App.dao.entities.Client;
import App.dao.entities.Employee;
import App.dao.repositories.ClientRepository;
import App.dao.repositories.EmployeeRepository;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.ProjectRepository.ProjectOverview;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

public class ProjectManagementFacade {
    private final ProjectRepository projects;
    private final EmployeeRepository employees;
    private final ClientRepository clients;

    public ProjectManagementFacade(ProjectRepository projects, EmployeeRepository employees,
                                   ClientRepository clients) {
        this.projects = Objects.requireNonNull(projects);
        this.employees = Objects.requireNonNull(employees);
        this.clients = Objects.requireNonNull(clients);
    }

    public DashboardOverview getDashboardOverview() {
        return new DashboardOverview(load(projects::findActiveForAdmin),
                load(employees::findAll), load(clients::findAll));
    }

    private static <T> Optional<List<T>> load(Supplier<List<T>> query) {
        try {
            return Optional.of(List.copyOf(query.get()));
        } catch (IllegalStateException failure) {
            return Optional.empty();
        }
    }

    // An absent section indicates a load failure. A present empty list is a successful load.
    public record DashboardOverview(Optional<List<ProjectOverview>> projects,
                                    Optional<List<Employee>> employees,
                                    Optional<List<Client>> clients) {
    }
}
