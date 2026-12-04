package App.patterns.state;

import App.dao.entities.Task;

public final class InProgressState implements TaskState {
    @Override
    public void next(Task task) {
        task.transitionTo(this, new CompletedState(), "100%");
    }

    @Override
    public void cancel(Task task) {
        task.transitionTo(this, new PendingState(), "0%");
    }

    @Override
    public String getStatusName() {
        return "InProgress";
    }
}
