package org.tbk.lightning.lnurl.example;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

@SpringBootTest
@ActiveProfiles("test")
class LnurlAuthExampleApplicationTest {

    @Autowired(required = false)
    private ApplicationContext applicationContext;

    @Autowired
    private DataSource dataSource;

    @Test
    void contextLoads() {
        assertThat(applicationContext, is(notNullValue()));
    }

    @Test
    void itShouldNeverRetireTheConnectionToTheInMemoryDatabase() throws Exception {
        // an in-memory database lives only as long as its connection - a retired connection
        // would be replaced with one to a new, empty database.
        HikariDataSource hikariDataSource = dataSource.unwrap(HikariDataSource.class);
        assertThat(hikariDataSource.getJdbcUrl(), is("jdbc:sqlite::memory:"));
        assertThat(hikariDataSource.getMaximumPoolSize(), is(1));
        assertThat(hikariDataSource.getMaxLifetime(), is(0L));
    }
}
