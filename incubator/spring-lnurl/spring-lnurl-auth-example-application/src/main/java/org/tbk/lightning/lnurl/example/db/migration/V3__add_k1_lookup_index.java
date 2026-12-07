package org.tbk.lightning.lnurl.example.db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.stereotype.Component;

import java.sql.PreparedStatement;

/**
 * Adds an index for looking up a linking key by its least recently used k1.
 * The lookup is executed on every poll of a waiting login session
 * and would otherwise scan the whole linking key table.
 */
@Component
public class V3__add_k1_lookup_index extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws Exception {
        String sql = "CREATE INDEX IF NOT EXISTS idx_lnurl_auth_linking_key_least_recently_used_k1 "
                     + "ON lnurl_auth_linking_key (least_recently_used_k1)";

        try (PreparedStatement statement = context.getConnection().prepareStatement(sql)) {
            statement.execute();
        }
    }
}
