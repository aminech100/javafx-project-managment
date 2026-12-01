package App.dao.repositories;

import App.dao.entities.Client;
import java.util.List;

public interface ClientRepository {

    List<Client> findAll();

    void add(Client client);

    int suggestNextId();
}