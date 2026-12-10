package uy.cargauy.ejb;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import javax.sql.DataSource;

import jakarta.annotation.Resource;
import jakarta.ejb.Stateless;
import uy.cargauy.common.DatabaseHealthService;

@Stateless
public class DatabaseHealthBean implements DatabaseHealthService {

    @Resource(lookup = "java:jboss/datasources/CargaDS")
    private DataSource dataSource;

    @Override
    public boolean isDatabaseAvailable() {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("select 1");
             ResultSet result = statement.executeQuery()) {

            return result.next() && result.getInt(1) == 1;
        } catch (SQLException exception) {
            return false;
        }
    }
}
