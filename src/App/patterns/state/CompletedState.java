package App.patterns.state;

import App.dao.entities.Task;

public final class CompletedState implements TaskState {
    @Override
    public void next(Task task) {
        // Completion is terminal; repeated next requests are harmless.
    }

    @Override
    public void cancel(Task task) {
        throw new IllegalStateException("A completed task cannot be cancelled");
    }

    @Override
    public String getStatusName() {
        return "Completed";
    }
}
