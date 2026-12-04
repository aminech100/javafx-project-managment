package App.patterns.state;

import App.dao.entities.Task;

public final class PendingState implements TaskState {
    @Override
    public void next(Task task) {
        task.transitionTo(this, new InProgressState(), "1%");
    }

    @Override
    public void cancel(Task task) {
        // No work has started, so there is nothing to reset.
    }

    @Override
    public String getStatusName() {
        return "Pending";
    }
}
