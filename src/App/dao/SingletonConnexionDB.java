package App.dao;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;

public class SingletonConnexionDB {

    private static SingletonConnexionDB instance;

    private SingletonConnexionDB() {
    }

    public static synchronized SingletonConnexionDB getInstance() {
        if (instance == null) {
            instance = new SingletonConnexionDB();
        }
        return instance;
    }

    public Connection getConnection() {
        return openConnection(System.getenv());
    }

    static Connection openConnection(Map<String, String> environment) {
        String url = environment.getOrDefault("EPMT_MYSQL_URL",
                "jdbc:mysql://localhost:3306/epmtdb?connectTimeout=3000&socketTimeout=5000");
        String user = environment.getOrDefault("EPMT_MYSQL_USER", "root");
        String password = environment.getOrDefault("EPMT_MYSQL_PASSWORD", "");
        try {
            return DriverManager.getConnection(url, user, password);
        } catch (SQLException e) {
            // Driver diagnostics may contain credentials or a connection URL.
            throw new IllegalStateException("Database connection unavailable. Check EPMT_MYSQL_* configuration.");
        }
    }
}
