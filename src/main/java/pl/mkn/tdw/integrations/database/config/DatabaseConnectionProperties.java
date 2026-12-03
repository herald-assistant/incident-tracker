package pl.mkn.tdw.integrations.database.config;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DatabaseConnectionProperties {

    private String jdbcUrl;
    private String driverClassName;
    private String un;
    private String pn;
    private String databaseAlias = "oracle";
    private String description;
}
