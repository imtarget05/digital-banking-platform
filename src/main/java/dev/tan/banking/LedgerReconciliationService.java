package dev.tan.banking;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

/** Read-only reconciliation query; it reports inconsistent transfers and never changes balances. */
@Service
public class LedgerReconciliationService {
    private static final String UNBALANCED_TRANSFERS_SQL = """
        SELECT t.id
        FROM transfers t
        LEFT JOIN ledger_entries e ON e.transfer_id = t.id
        GROUP BY t.id, t.amount, t.source_account_id, t.destination_account_id
        HAVING COUNT(e.id) <> 2
            OR COUNT(e.id) FILTER (WHERE e.amount < 0) <> 1
            OR COUNT(e.id) FILTER (WHERE e.amount > 0) <> 1
            OR COALESCE(SUM(e.amount), 0) <> 0
            OR COALESCE(SUM(e.amount) FILTER (WHERE e.account_id = t.source_account_id), 0) <> -t.amount
            OR COALESCE(SUM(e.amount) FILTER (WHERE e.account_id = t.destination_account_id), 0) <> t.amount
        ORDER BY t.id
        """;

    private final JdbcTemplate jdbc;

    public LedgerReconciliationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<String> findUnbalancedTransferIds() {
        return jdbc.query(UNBALANCED_TRANSFERS_SQL, (result, rowNumber) -> result.getString("id"));
    }
}
