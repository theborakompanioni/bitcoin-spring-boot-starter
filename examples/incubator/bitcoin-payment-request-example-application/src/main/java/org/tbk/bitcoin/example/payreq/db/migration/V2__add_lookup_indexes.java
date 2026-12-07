package org.tbk.bitcoin.example.payreq.db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.stereotype.Component;

import java.sql.PreparedStatement;
import java.util.List;

/**
 * Adds indexes for lookups that are executed repeatedly against growing tables.
 * SQLite does not index foreign key columns automatically, so without these
 * indexes every lookup scans the whole table.
 */
@Component
public class V2__add_lookup_indexes extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws Exception {
        List<String> statements = List.of(
                // loading the line items of an order (on every order load)
                "CREATE INDEX IF NOT EXISTS idx_customer_order_line_item_order_id ON customer_order_line_item (order_id)",
                // PaymentRequests#findByOrder (on every order reevaluation)
                "CREATE INDEX IF NOT EXISTS idx_payment_request_order_id ON payment_request (order_id)",
                // finding open onchain payment requests (on every new block)
                "CREATE INDEX IF NOT EXISTS idx_payment_request_status_dtype ON payment_request (status, dtype)",
                // BitcoinBlockSpecifications#byHash (on every block confirmation event)
                "CREATE INDEX IF NOT EXISTS idx_bitcoin_block_hash ON bitcoin_block (hash)"
        );

        for (String sql : statements) {
            try (PreparedStatement statement = context.getConnection().prepareStatement(sql)) {
                statement.execute();
            }
        }
    }
}
