package org.upyog.family.testsupport;

import org.mockito.stubbing.Answer;
import org.springframework.jdbc.core.RowMapper;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

/**
 * Mockito helpers for exercising JDBC {@link RowMapper} callbacks in unit tests.
 */
public final class MockResultSetSupport {

    private MockResultSetSupport() {
    }

    public static ResultSet resultSet(Map<String, Object> columns) throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        for (Map.Entry<String, Object> entry : columns.entrySet()) {
            String column = entry.getKey();
            Object value = entry.getValue();
            lenient().when(rs.getObject(column)).thenReturn(value);
            if (value == null) {
                lenient().when(rs.getString(column)).thenReturn(null);
                lenient().when(rs.getLong(column)).thenReturn(0L);
                lenient().when(rs.getBoolean(column)).thenReturn(false);
                lenient().when(rs.getBigDecimal(column)).thenReturn(null);
            } else if (value instanceof String s) {
                lenient().when(rs.getString(column)).thenReturn(s);
            } else if (value instanceof Long l) {
                lenient().when(rs.getLong(column)).thenReturn(l);
            } else if (value instanceof Integer i) {
                lenient().when(rs.getLong(column)).thenReturn(i.longValue());
                lenient().when(rs.getObject(column)).thenReturn(i);
            } else if (value instanceof Boolean b) {
                lenient().when(rs.getBoolean(column)).thenReturn(b);
            } else if (value instanceof BigDecimal bd) {
                lenient().when(rs.getBigDecimal(column)).thenReturn(bd);
            } else {
                lenient().when(rs.getString(column)).thenReturn(String.valueOf(value));
            }
        }
        return rs;
    }

    public static ResultSet scrollingResultSet(List<Map<String, Object>> rows) throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        int[] index = { -1 };
        lenient().when(rs.next()).thenAnswer(inv -> {
            index[0]++;
            return index[0] < rows.size();
        });
        Answer<Object> read = inv -> {
            String column = inv.getArgument(0);
            Object value = rows.get(index[0]).get(column);
            if (inv.getMethod().getName().equals("getLong") && value instanceof Number n) {
                return n.longValue();
            }
            if (inv.getMethod().getName().equals("getBoolean") && value instanceof Boolean b) {
                return b;
            }
            if (inv.getMethod().getName().equals("getBigDecimal") && value instanceof BigDecimal bd) {
                return bd;
            }
            if (inv.getMethod().getName().equals("getString")) {
                return value != null ? String.valueOf(value) : null;
            }
            if (inv.getMethod().getName().equals("getObject")) {
                return value;
            }
            if (inv.getMethod().getName().equals("wasNull")) {
                return value == null;
            }
            return value;
        };
        lenient().when(rs.getString(anyString())).thenAnswer(read);
        lenient().when(rs.getLong(anyString())).thenAnswer(read);
        lenient().when(rs.getBoolean(anyString())).thenAnswer(read);
        lenient().when(rs.getBigDecimal(anyString())).thenAnswer(read);
        lenient().when(rs.getObject(anyString())).thenAnswer(read);
        lenient().when(rs.wasNull()).thenAnswer(read);
        return rs;
    }

    @SuppressWarnings("unchecked")
    public static <T> List<T> invokeRowMapper(RowMapper<T> mapper, Map<String, Object> columns) throws SQLException {
        return List.of(mapper.mapRow(resultSet(columns), 0));
    }
}