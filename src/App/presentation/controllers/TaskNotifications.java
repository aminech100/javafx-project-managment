package App.presentation.controllers;

import App.patterns.observer.ProjectSubject;

import java.util.logging.Level;
import java.util.logging.Logger;

final class TaskNotifications {
    private static final Logger LOGGER = Logger.getLogger(TaskNotifications.class.getName());

    private TaskNotifications() {
    }

    static void publish(String eventType, Object task) {
        try {
            ProjectSubject.getInstance().notifyObservers(eventType, task);
        } catch (RuntimeException failure) {
            // Persistence has already succeeded. A subscriber failure must not report a failed save.
            LOGGER.log(Level.WARNING, "Task persistence succeeded, but observer notification failed for " + eventType, failure);
        }
    }
}
