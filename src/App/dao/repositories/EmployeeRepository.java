package App.dao.repositories;

import App.dao.entities.Employee;

import java.util.List;

public interface EmployeeRepository {
    List<Employee> findAll();

    int suggestNextId();

    void add(Employee employee, String gender, String username, String password);
}
