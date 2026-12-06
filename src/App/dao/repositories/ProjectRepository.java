package App.dao.repositories;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ProjectRepository {
    List<ProjectOverview> findActiveForAdmin();

    List<ProjectOverview> findAssignedForEmployee(int employeeId);

    List<ProjectSummary> findAllSummariesForAdmin();

    List<ProjectSummary> findSummariesForEmployee(int employeeId);

    Optional<ProjectDates> findDatesById(int projectId);

    int suggestNextId();

    void add(NewProject project);

    /** Creates the project and all supplied tasks atomically, or persists none of them.
     * Existing IDs/names are checked, but uniqueness across concurrent writers requires schema constraints.
     */
    CreationResult addWithTasks(NewProject project, List<TaskRepository.NewTask> tasks);

    enum CreationResult { CREATED, PROJECT_ID_EXISTS, DUPLICATE_TASK_NAME, EMPLOYEE_NOT_FOUND, CLIENT_NOT_FOUND }

    record ProjectOverview(int id, String name, LocalDate startDate, LocalDate endDate, int estimatedDays) {}

    record ProjectSummary(ProjectOverview project, int clientId, String clientName) {}

    record ProjectDates(LocalDate startDate, LocalDate endDate) {}

    record NewProject(int id, String name, LocalDate startDate, LocalDate endDate, int estimatedDays, int clientId) {}
}
