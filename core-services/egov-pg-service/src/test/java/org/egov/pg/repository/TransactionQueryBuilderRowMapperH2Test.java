package org.egov.pg.repository;

import org.egov.pg.models.Transaction;
import org.egov.pg.web.models.TransactionCriteria;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * Executes the real search SQL built by {@link TransactionQueryBuilder} and maps rows via
 * {@link TransactionRowMapper}, ensuring {@code dump.txn_response} is selected.
 */
public class TransactionQueryBuilderRowMapperH2Test {

    private DataSource dataSource;
    private JdbcTemplate jdbcTemplate;

    @Before
    public void setUp() {
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName("org.h2.Driver");
        ds.setUrl("jdbc:h2:mem:pg_txn_query;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        ds.setUsername("sa");
        ds.setPassword("");
        this.dataSource = ds;
        this.jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("CREATE TABLE eg_pg_transactions ("
                + "txn_id VARCHAR(64) PRIMARY KEY, txn_amount VARCHAR(32), txn_status VARCHAR(32), "
                + "txn_status_msg VARCHAR(255), gateway VARCHAR(32), module VARCHAR(32), consumer_code VARCHAR(64), "
                + "bill_id VARCHAR(64), product_info VARCHAR(255), user_uuid VARCHAR(64), user_name VARCHAR(128), "
                + "mobile_number VARCHAR(32), email_id VARCHAR(128), name VARCHAR(128), user_tenant_id VARCHAR(32), "
                + "tenant_id VARCHAR(32), gateway_txn_id VARCHAR(64), gateway_payment_mode VARCHAR(32), "
                + "gateway_status_code VARCHAR(32), gateway_status_msg VARCHAR(255), receipt VARCHAR(64), "
                + "additional_details VARCHAR(65535), created_by VARCHAR(64), created_time BIGINT, "
                + "last_modified_by VARCHAR(64), last_modified_time BIGINT)");
        jdbcTemplate.execute("CREATE TABLE eg_pg_transactions_dump ("
                + "txn_id VARCHAR(64) PRIMARY KEY, txn_response VARCHAR(65535))");
        jdbcTemplate.update(
                "INSERT INTO eg_pg_transactions (txn_id, txn_amount, txn_status, gateway, module, consumer_code, "
                        + "bill_id, product_info, user_uuid, user_name, mobile_number, email_id, name, "
                        + "user_tenant_id, tenant_id, gateway_txn_id, gateway_payment_mode, gateway_status_code, "
                        + "gateway_status_msg, created_by, created_time, last_modified_by, last_modified_time) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                "TXN_H2_1", "100", "PENDING", "NTTDATA", "PT", "CC1", "B1", "info", "u1", "user", "999", "a@b.com",
                "Test", "pb", "pb", "GW1", "CARD", "200", "OK", "system", 1L, "system", 2L);
        jdbcTemplate.update(
                "INSERT INTO eg_pg_transactions_dump (txn_id, txn_response) VALUES (?, ?)",
                "TXN_H2_1",
                "{\"payInstrument\":[{\"payDetails\":{\"atomTxnId\":\"ATOM1\"}}]}");
    }

    @After
    public void tearDown() {
        jdbcTemplate.execute("DROP TABLE IF EXISTS eg_pg_transactions_dump");
        jdbcTemplate.execute("DROP TABLE IF EXISTS eg_pg_transactions");
    }

    @Test
    public void searchSqlJoinsDumpAndRowMapperReadsTxnResponse() {
        TransactionCriteria criteria = TransactionCriteria.builder().txnId("TXN_H2_1").build();
        List<Object> params = new ArrayList<>();
        String sql = TransactionQueryBuilder.getPaymentSearchQueryByCreatedTimeRange(criteria, params);

        List<Transaction> rows = jdbcTemplate.query(sql, params.toArray(), new TransactionRowMapper());

        assertEquals(1, rows.size());
        Transaction txn = rows.get(0);
        assertEquals("TXN_H2_1", txn.getTxnId());
        assertEquals("ATOM1", txn.getAtomTxnId());
    }
}