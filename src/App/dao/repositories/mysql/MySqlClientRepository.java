package App.dao.repositories.mysql;

import App.dao.SingletonConnexionDB;
import App.dao.entities.Client;
import App.dao.repositories.ClientRepository;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class MySqlClientRepository implements ClientRepository {

    @Override
    public List<Client> findAll() {
        List<Client> clients = new ArrayList<>();

        String sql =
                "SELECT id, name, contact_person, phone, address FROM client";

        try (Connection connection = getConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                Client client = new Client(
                        rs.getString("id"),
                        rs.getString("name"),
                        rs.getString("contact_person"),
                        rs.getString("phone"),
                        rs.getString("address")
                );

                clients.add(client);
            }

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Unable to retrieve clients", e
            );
        }

        return clients;
    }

    @Override
    public void add(Client client) {
        String sql =
                "INSERT INTO client(name, contact_person, phone, address) " +
                        "VALUES (?, ?, ?, ?)";

        try (Connection connection = getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {

            ps.setString(1, client.getClientName());
            ps.setString(2, client.getContactPerson());
            ps.setString(3, client.getPhone());
            ps.setString(4, client.getAddress());

            ps.executeUpdate();

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Unable to add client", e
            );
        }
    }

    @Override
    public int suggestNextId() {
        String sql =
                "SELECT COALESCE(MAX(id), 0) + 1 AS next_id FROM client";

        try (Connection connection = getConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            if (rs.next()) {
                return rs.getInt("next_id");
            }

            throw new IllegalStateException(
                    "Unable to determine the next client ID"
            );

        } catch (SQLException e) {
            throw new IllegalStateException(
                    "Unable to retrieve the next client ID", e
            );
        }
    }

    private Connection getConnection() {
        Connection connection =
                SingletonConnexionDB.getInstance().getConnection();

        if (connection == null) {
            throw new IllegalStateException(
                    "Database connection unavailable"
            );
        }

        return connection;
    }
}
