package App.dao.repositories;

import App.dao.entities.Task;

import java.time.LocalDate;
import java.util.List;

public interface TaskRepository {
    List<Task> findByProjectId(int projectId);

    List<String> findDependencyNamesByProjectId(int projectId);

    List<GanttTask> findGanttTasksByProjectId(int projectId);

    CreateResult add(NewTask task);

    MutationResult updateProgress(int projectId, String taskName, String progress);

    MutationResult delete(int projectId, String taskName);

    /** Reassigns only an unambiguous project/name match; identity uniqueness is not enforced by the schema. */
    AssignmentResult assignEmployee(int projectId, String taskName, int employeeId);

    enum AssignmentResult { ASSIGNED, UNCHANGED, NOT_FOUND, AMBIGUOUS, EMPLOYEE_NOT_FOUND }

    record TaskAssignment(int projectId, String taskName, int employeeId) {
        public TaskAssignment {
            if (projectId <= 0 || employeeId <= 0 || taskName == null || taskName.isBlank() || taskName.length() > 500) {
                throw new IllegalArgumentException("Invalid task assignment");
            }
        }
    }

    enum CreateResult { CREATED, DUPLICATE_NAME }

    enum MutationResult { APPLIED, NOT_FOUND, AMBIGUOUS }

    record NewTask(int projectId, String name, LocalDate startDate, LocalDate endDate,
                   int durationDays, String color, String dependencyName, int employeeId) {}

    record GanttTask(String name, LocalDate startDate, LocalDate endDate, String color) {}
}
