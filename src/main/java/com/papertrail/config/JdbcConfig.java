package com.papertrail.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import javax.sql.DataSource;

/**
 * JDBC configuration.
 *
 * <p>Exposes a {@link NamedParameterJdbcTemplate} over the same pooled
 * {@link DataSource} as the plain {@code JdbcTemplate}. DAOs that build
 * queries with several parameters ({@code UserDao}, {@code CategoryDao})
 * prefer named parameters ({@code :role}) over positional ones ({@code ?}) —
 * the SQL stays readable and parameter order mistakes become impossible.
 */
@Configuration
public class JdbcConfig {

    /**
     * Named-parameter JDBC template over the pooled data source.
     *
     * @param dataSource the HikariCP-backed data source (auto-configured)
     * @return template for DAOs that prefer {@code :named} over positional parameters
     */
    @Bean
    public NamedParameterJdbcTemplate namedParameterJdbcTemplate(DataSource dataSource) {
        return new NamedParameterJdbcTemplate(dataSource);
    }
}
