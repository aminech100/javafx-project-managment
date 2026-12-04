package App.patterns.state;

import App.dao.entities.Task;

/** State-dependent lifecycle operations; implementations decide the next state. */
public interface TaskState {
    void next(Task task);
    void cancel(Task task);
    String getStatusName();
}
