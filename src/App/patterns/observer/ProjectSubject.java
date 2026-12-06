package App.patterns.observer;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public class ProjectSubject implements Subject {
    private static final Logger LOGGER = Logger.getLogger(ProjectSubject.class.getName());
    private static volatile ProjectSubject instance;
    private final List<Observer> observers = new ArrayList<>();

    private ProjectSubject() {}

    public static ProjectSubject getInstance() {
        if (instance == null) {
            synchronized (ProjectSubject.class) {
                if (instance == null) {
                    instance = new ProjectSubject();
                }
            }
        }
        return instance;
    }

    @Override
    public synchronized void attach(Observer observer) {
        if (observer != null && !observers.contains(observer)) {
            observers.add(observer);
        }
    }

    @Override
    public synchronized void detach(Observer observer) {
        observers.remove(observer);
    }

    @Override
    public void notifyObservers(String eventType, Object data) {
        List<Observer> snapshot;
        synchronized (this) {
            snapshot = new ArrayList<>(observers);
        }
        for (Observer observer : snapshot) {
            try {
                observer.update(eventType, data);
            } catch (RuntimeException failure) {
                LOGGER.log(Level.WARNING, "Observer failed while handling event " + eventType, failure);
            }
        }
    }
}
