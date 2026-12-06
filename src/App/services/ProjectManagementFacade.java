package App.services;

import App.dao.entities.Client;
import App.dao.entities.Employee;
import App.dao.repositories.ClientRepository;
import App.dao.repositories.EmployeeRepository;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.TaskRepository;
import App.dao.repositories.ProjectRepository.ProjectDates;
import App.dao.repositories.ProjectRepository.ProjectSummary;
import App.dao.repositories.TaskRepository.GanttTask;
import App.dao.repositories.ProjectRepository.ProjectOverview;
import App.patterns.observer.ProjectSubject;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

public class ProjectManagementFacade {
    private static final Logger LOGGER = Logger.getLogger(ProjectManagementFacade.class.getName());
    private final ProjectRepository projects;
    private final EmployeeRepository employees;
    private final ClientRepository clients;
    private final TaskRepository tasks;

    public ProjectManagementFacade(ProjectRepository projects, EmployeeRepository employees,
                                   ClientRepository clients, TaskRepository tasks) {
        this.projects = Objects.requireNonNull(projects);
        this.employees = Objects.requireNonNull(employees);
        this.clients = Objects.requireNonNull(clients);
        this.tasks = Objects.requireNonNull(tasks);
    }

    public DashboardOverview getDashboardOverview() {
        return new DashboardOverview(load(projects::findActiveForAdmin),
                load(employees::findAll), load(clients::findAll));
    }

    public ProjectRepository.CreationResult createProjectWithTasks(ProjectRepository.NewProject project,
                                                                  List<TaskRepository.NewTask> tasks) {
        if (project == null || tasks == null || tasks.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Project and tasks are required");
        }
        List<TaskRepository.NewTask> batch = List.copyOf(tasks);
        var result = projects.addWithTasks(project, batch);
        if (result == ProjectRepository.CreationResult.CREATED) {
            // The repository returns CREATED only after committing the complete batch.
            for (var task : batch) {
                try {
                    ProjectSubject.getInstance().notifyObservers("TASK_ADDED", task);
                } catch (RuntimeException failure) {
                    LOGGER.log(Level.WARNING, "Task committed, but observer notification failed", failure);
                }
            }
        }
        return result;
    }

    public TaskRepository.AssignmentResult assignTaskToEmployee(String userRole, int persistedProjectId,
                                                               String taskName, int employeeId) {
        if (!"ADMIN_AUTH".equals(userRole)) {
            throw new SecurityException("Only administrators may assign tasks");
        }
        var assignment = new TaskRepository.TaskAssignment(persistedProjectId, taskName, employeeId);
        var result = tasks.assignEmployee(assignment.projectId(), assignment.taskName(), assignment.employeeId());
        if (result == TaskRepository.AssignmentResult.ASSIGNED) {
            try {
                ProjectSubject.getInstance().notifyObservers("TASK_ASSIGNED", assignment);
            } catch (RuntimeException failure) {
                LOGGER.log(Level.WARNING, "Task assignment committed, but observer notification failed", failure);
            }
        }
        return result;
    }

    public NewProjectOptions prepareNewProject() {
        int suggestedId;
        try {
            suggestedId = projects.suggestNextId();
        } catch (IllegalStateException failure) {
            return new NewProjectOptions(OptionalInt.empty(), Optional.empty());
        }
        return new NewProjectOptions(OptionalInt.of(suggestedId), load(clients::findAll));
    }

    public TaskFormOptions prepareTaskForm(int projectId) {
        if (projectId <= 0) {
            throw new IllegalArgumentException("A persisted project ID is required");
        }
        var dependencies = load(() -> tasks.findDependencyNamesByProjectId(projectId));
        var employeeChoices = dependencies.isPresent() ? load(employees::findAll) : Optional.<List<Employee>>empty();
        return new TaskFormOptions(dependencies, employeeChoices);
    }

    public GanttData getProjectGanttData(int projectId) {
        Optional<ProjectDates> dates;
        try {
            dates = projects.findDatesById(projectId);
        } catch (IllegalStateException failure) {
            return new GanttData(GanttStatus.DATES_UNAVAILABLE, Optional.empty(), List.of());
        }
        if (dates.isEmpty()) {
            return new GanttData(GanttStatus.DATES_NOT_FOUND, dates, List.of());
        }
        try {
            return new GanttData(GanttStatus.READY, dates,
                    List.copyOf(tasks.findGanttTasksByProjectId(projectId)));
        } catch (IllegalStateException | IllegalArgumentException failure) {
            return new GanttData(GanttStatus.TASKS_UNAVAILABLE, dates, List.of());
        }
    }

    public List<ProjectSummary> getProjectSummaries(String userRole, int employeeId) {
        if ("ADMIN_AUTH".equals(userRole)) {
            return projects.findAllSummariesForAdmin();
        }
        if ("EMPLOYEE_AUTH".equals(userRole)) {
            return projects.findSummariesForEmployee(employeeId);
        }
        return List.of();
    }

    public record NewProjectOptions(OptionalInt suggestedId, Optional<List<Client>> clients) {
    }

    public record TaskFormOptions(Optional<List<String>> dependencies, Optional<List<Employee>> employees) {
    }

    public enum GanttStatus { READY, DATES_UNAVAILABLE, DATES_NOT_FOUND, TASKS_UNAVAILABLE }

    public record GanttData(GanttStatus status, Optional<ProjectDates> dates, List<GanttTask> tasks) {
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
