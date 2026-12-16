package dev.linkloom;

import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("render")
class RenderDatabase {
    @Bean
    @ConfigurationProperties("spring.datasource.hikari")
    HikariDataSource dataSource(@Value("${RENDER_POSTGRES_URL}") String connectionString,
                                @Value("${DATABASE_USER}") String user,
                                @Value("${DATABASE_PASSWORD}") String password) {
        URI uri;
        try {
            uri = URI.create(connectionString);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Check the configured Render Postgres connection URL.");
        }
        if (!"postgresql".equals(uri.getScheme()) && !"postgres".equals(uri.getScheme())
            || uri.getHost() == null || uri.getRawPath() == null || uri.getRawPath().length() < 2) {
            throw new IllegalStateException("Check the configured Render Postgres connection URL.");
        }
        String port = uri.getPort() == -1 ? "" : ":" + uri.getPort();
        String parameters = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery();
        HikariDataSource source = new HikariDataSource();
        source.setJdbcUrl("jdbc:postgresql://" + uri.getHost() + port + uri.getRawPath() + parameters);
        source.setUsername(user);
        source.setPassword(password);
        return source;
    }
}
