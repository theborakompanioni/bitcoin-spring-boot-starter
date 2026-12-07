package org.tbk.lightning.lnurl.example.db.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

/**
 * Verifies with SQLite's {@code EXPLAIN QUERY PLAN} that the user lookups use indexes.
 * The statements are the native queries of {@code WalletUsers}.
 */
class MigrationQueryPlanTest {

    private static final String USER_BY_LEAST_RECENTLY_USED_K1 = "SELECT wu.* FROM lnurl_auth_wallet_user wu "
            + "INNER JOIN lnurl_auth_linking_key lk ON lk.lnurl_auth_wallet_user_id = wu.id AND lk.least_recently_used_k1 = 'k1' "
            + "LIMIT 1";

    private static final String USER_BY_LINKING_KEY = "SELECT wu.* FROM lnurl_auth_wallet_user wu "
            + "INNER JOIN lnurl_auth_linking_key lk ON lk.lnurl_auth_wallet_user_id = wu.id AND lk.linking_key = 'key' "
            + "LIMIT 1";

    @TempDir
    Path tempDir;

    private String jdbcUrl;

    @BeforeEach
    void setUp() {
        this.jdbcUrl = "jdbc:sqlite:" + tempDir.resolve("test.db");
    }

    private void migrate(String target) {
        Flyway.configure()
                .dataSource(jdbcUrl, null, null)
                .javaMigrations(new V1__init(), new V2__spring_session(), new V3__add_k1_lookup_index())
                .target(target)
                .load()
                .migrate();
    }

    @Test
    void itShouldScanLinkingKeysByK1WithoutIndex() throws SQLException {
        migrate("2");

        // proves the assumption that this lookup is a full table scan with the initial schema
        assertThat(queryPlan(USER_BY_LEAST_RECENTLY_USED_K1), hasItem(startsWith("SCAN lk")));
    }

    @Test
    void itShouldUseIndexesForUserLookups() throws SQLException {
        migrate("latest");

        assertThat(queryPlan(USER_BY_LEAST_RECENTLY_USED_K1), contains(
                "SEARCH lk USING INDEX idx_lnurl_auth_linking_key_least_recently_used_k1 (least_recently_used_k1=?)",
                "SEARCH wu USING INDEX sqlite_autoindex_lnurl_auth_wallet_user_1 (id=?)"));

        // already covered by the unique constraint on 'linking_key'
        assertThat(queryPlan(USER_BY_LINKING_KEY), hasItem(startsWith("SEARCH lk USING INDEX")));
        assertThat(queryPlan(USER_BY_LINKING_KEY), everyItem(not(startsWith("SCAN"))));
    }

    private List<String> queryPlan(String sql) throws SQLException {
        List<String> details = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("EXPLAIN QUERY PLAN " + sql)) {
            while (rs.next()) {
                details.add(rs.getString("detail"));
            }
        }
        return details;
    }
}
