package org.egov.user.testsupport;

import org.mockito.stubbing.OngoingStubbing;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.HashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Fluent helpers for Mockito-based {@link ResultSet} stubs used by row-mapper unit tests.
 */
public final class MockResultSetSupport {

    private MockResultSetSupport() {
    }

    public static class ResultSetStub {
        private final ResultSet rs;
        private final Map<String, Object> values = new HashMap<>();

        ResultSetStub(ResultSet rs) {
            this.rs = rs;
        }

        public ResultSetStub string(String column, String value) {
            values.put(column.toLowerCase(), value);
            return this;
        }

        public ResultSetStub integer(String column, int value) {
            values.put(column.toLowerCase(), value);
            return this;
        }

        public ResultSetStub longValue(String column, long value) {
            values.put(column.toLowerCase(), value);
            return this;
        }

        public ResultSetStub bool(String column, boolean value) {
            values.put(column.toLowerCase(), value);
            return this;
        }

        public ResultSetStub date(String column, Date value) {
            values.put(column.toLowerCase(), value);
            return this;
        }

        public ResultSetStub timestamp(String column, Timestamp value) {
            values.put(column.toLowerCase(), value);
            return this;
        }

        public ResultSetStub dbl(String column, double value) {
            values.put(column.toLowerCase(), value);
            return this;
        }

        public ResultSet build() throws SQLException {
            when(rs.getString(anyString())).thenAnswer(inv -> {
                String col = inv.getArgument(0);
                Object v = values.get(col.toLowerCase());
                return v instanceof String ? v : (v != null ? v.toString() : null);
            });
            when(rs.getInt(anyString())).thenAnswer(inv -> {
                Object v = values.get(((String) inv.getArgument(0)).toLowerCase());
                return v instanceof Number ? ((Number) v).intValue() : 0;
            });
            when(rs.getLong(anyString())).thenAnswer(inv -> {
                Object v = values.get(((String) inv.getArgument(0)).toLowerCase());
                return v instanceof Number ? ((Number) v).longValue() : 0L;
            });
            when(rs.getBoolean(anyString())).thenAnswer(inv -> {
                Object v = values.get(((String) inv.getArgument(0)).toLowerCase());
                return v instanceof Boolean ? (Boolean) v : false;
            });
            when(rs.getDate(anyString())).thenAnswer(inv -> {
                Object v = values.get(((String) inv.getArgument(0)).toLowerCase());
                return v instanceof Date ? (Date) v : null;
            });
            when(rs.getTimestamp(anyString())).thenAnswer(inv -> {
                Object v = values.get(((String) inv.getArgument(0)).toLowerCase());
                return v instanceof Timestamp ? (Timestamp) v : null;
            });
            when(rs.getDouble(anyString())).thenAnswer(inv -> {
                Object v = values.get(((String) inv.getArgument(0)).toLowerCase());
                return v instanceof Number ? ((Number) v).doubleValue() : 0d;
            });
            when(rs.wasNull()).thenReturn(false);
            return rs;
        }
    }

    public static ResultSetStub stub(String... columnNames) throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        ResultSetMetaData meta = mock(ResultSetMetaData.class);
        when(rs.getMetaData()).thenReturn(meta);
        when(meta.getColumnCount()).thenReturn(columnNames.length);
        for (int i = 0; i < columnNames.length; i++) {
            int idx = i + 1;
            String name = columnNames[i];
            when(meta.getColumnLabel(eq(idx))).thenReturn(name);
            when(meta.getColumnName(eq(idx))).thenReturn(name);
        }
        return new ResultSetStub(rs);
    }

    public static void singleRow(ResultSet rs, OngoingStubbing<Boolean> nextStub) {
        nextStub.thenReturn(true, false);
    }
}