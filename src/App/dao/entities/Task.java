package App.dao.entities;

import App.models.composite.ProjectItem;
import App.patterns.state.TaskState;
import App.patterns.state.PendingState;
import App.patterns.state.InProgressState;
import App.patterns.state.CompletedState;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Entity representing a project task.
 * Acts as a Leaf in the GoF Composite pattern.
 * Implements clean Java POJO encapsulation with the GoF Builder pattern.
 */
public class Task implements ProjectItem {
    private String taskName;
    private String taskTime;
    private String taskStartDate;
    private String taskEndDate;
    private String taskProgress;
    private TaskState state = new PendingState();
    private String taskColor;
    private String taskDependency;
    private String taskAssigned;

    public Task() {
    }

    private Task(Builder builder) {
        this.taskName = builder.taskName;
        this.taskTime = builder.taskTime;
        this.taskStartDate = builder.taskStartDate;
        this.taskEndDate = builder.taskEndDate;
        setTaskProgress(builder.taskProgress);
        this.taskColor = builder.taskColor;
        this.taskDependency = builder.taskDependency;
        this.taskAssigned = builder.taskAssigned;
    }

    // --- ProjectItem (Composite Leaf implementation) ---

    @Override
    public String getTitle() {
        return getTaskName();
    }

    @Override
    public int getDuration() {
        if (taskTime == null || taskTime.trim().isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(taskTime.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @Override
    public double getProgress() {
        if (taskProgress == null || taskProgress.trim().isEmpty()) {
            return 0.0;
        }
        try {
            String progress = taskProgress.trim();
            if (progress.endsWith("%")) {
                progress = progress.substring(0, progress.length() - 1).trim();
            }
            return Double.parseDouble(progress);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    @Override
    public void print(String indent) {
        System.out.println(indent + "- [Task] " + getTitle() + " (Duration: " + getDuration() + "h, Progress: " + getProgress() + "%)");
    }


    public String getTaskName() { return taskName; }
    public String getTaskTime() { return taskTime; }
    public String getTaskStartDate() { return taskStartDate; }
    public String getTaskEndDate() { return taskEndDate; }
    public String getTaskProgress() { return taskProgress; }
    public String getTaskColor() { return taskColor; }
    public String getTaskDependency() { return taskDependency; }
    public String getTaskAssigned() { return taskAssigned; }
    public String getTaskAssinged() { return taskAssigned; }

    public void setTaskName(String taskName) { this.taskName = taskName; }
    public void setTaskTime(String taskTime) { this.taskTime = taskTime; }
    public void setTaskStartDate(String taskStartDate) { this.taskStartDate = taskStartDate; }
    public void setTaskEndDate(String taskEndDate) { this.taskEndDate = taskEndDate; }
    /** Keeps the stored representation unchanged; state is a projection of progress. */
    public void setTaskProgress(String taskProgress) {
        TaskState mapped = stateForProgress(taskProgress);
        this.taskProgress = taskProgress;
        // Legacy malformed data stays readable, but cannot drive lifecycle operations.
        this.state = mapped == null ? new PendingState() : mapped;
    }

    public String getStatusName() {
        requireValidProgress();
        return state.getStatusName();
    }

    public void next() {
        requireValidProgress();
        state.next(this);
    }

    /** Cancelling means resetting unfinished work, not deleting or persisting a task. */
    public void cancel() {
        requireValidProgress();
        state.cancel(this);
    }

    /** Used by the current ConcreteState to change state and progress together. */
    public void transitionTo(TaskState current, TaskState next, String progress) {
        Objects.requireNonNull(next, "Next state cannot be null");
        if (current != state) {
            throw new IllegalStateException("Only the current state can transition this task");
        }
        TaskState mapped = stateForProgress(progress);
        if (mapped == null || mapped.getClass() != next.getClass()) {
            throw new IllegalArgumentException("State must agree with task progress");
        }
        this.taskProgress = progress;
        this.state = next;
    }

    private void requireValidProgress() {
        if (stateForProgress(taskProgress) == null) {
            throw new IllegalStateException("Task progress is not a percentage between 0 and 100");
        }
    }

    private static TaskState stateForProgress(String progress) {
        // Uninitialised POJOs and empty legacy values represent work not yet started.
        if (progress == null || progress.isBlank()) {
            return new PendingState();
        }
        String value = progress.trim();
        if (value.endsWith("%")) {
            value = value.substring(0, value.length() - 1).trim();
        }
        if (!value.matches("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)")) {
            return null;
        }
        BigDecimal number = new BigDecimal(value);
        if (number.signum() < 0 || number.compareTo(BigDecimal.valueOf(100)) > 0) {
            return null;
        }
        if (number.signum() == 0) {
            return new PendingState();
        }
        return number.compareTo(BigDecimal.valueOf(100)) == 0
                ? new CompletedState() : new InProgressState();
    }
    public void setTaskColor(String taskColor) { this.taskColor = taskColor; }
    public void setTaskDependency(String taskDependency) { this.taskDependency = taskDependency; }
    public void setTaskAssigned(String taskAssigned) { this.taskAssigned = taskAssigned; }
    public void setTaskAssinged(String taskAssinged) { this.taskAssigned = taskAssinged; }


    public static class Builder {
        private String taskName;
        private String taskTime = "0";
        private String taskStartDate = "";
        private String taskEndDate = "";
        private String taskProgress = "0";
        private String taskColor = "#000000";
        private String taskDependency = "";
        private String taskAssigned = "";

        public Builder(String taskName) {
            this.taskName = taskName;
        }

        public Builder taskTime(String taskTime) {
            this.taskTime = taskTime;
            return this;
        }

        public Builder taskStartDate(String taskStartDate) {
            this.taskStartDate = taskStartDate;
            return this;
        }

        public Builder taskEndDate(String taskEndDate) {
            this.taskEndDate = taskEndDate;
            return this;
        }

        public Builder taskProgress(String taskProgress) {
            this.taskProgress = taskProgress;
            return this;
        }

        public Builder taskColor(String taskColor) {
            this.taskColor = taskColor;
            return this;
        }

        public Builder taskDependency(String taskDependency) {
            this.taskDependency = taskDependency;
            return this;
        }

        public Builder taskAssigned(String taskAssigned) {
            this.taskAssigned = taskAssigned;
            return this;
        }

        public Task build() {
            if (taskName == null || taskName.trim().isEmpty()) {
                throw new IllegalArgumentException("Task name cannot be empty.");
            }
            return new Task(this);
        }
    }
}
