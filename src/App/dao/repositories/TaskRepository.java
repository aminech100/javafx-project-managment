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

    enum CreateResult { CREATED, DUPLICATE_NAME }

    enum MutationResult { APPLIED, NOT_FOUND, AMBIGUOUS }

    record NewTask(int projectId, String name, LocalDate startDate, LocalDate endDate,
                   int durationDays, String color, String dependencyName, int employeeId) {}

    record GanttTask(String name, LocalDate startDate, LocalDate endDate, String color) {}
}
