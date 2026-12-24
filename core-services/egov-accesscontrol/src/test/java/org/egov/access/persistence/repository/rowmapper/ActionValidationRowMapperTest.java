package org.egov.access.persistence.repository.rowmapper;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import java.sql.ResultSet;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class ActionValidationRowMapperTest {
	@Mock
	private ResultSet resultSet;

	@Test
	public void testActionValidationRowMapperShouldReturnTrueIfActionIsValidated() throws SQLException {
		ActionValidationRowMapper actionValidationRowMapper = new ActionValidationRowMapper();
		when(resultSet.getBoolean("exists")).thenReturn(true);
		assertThat(actionValidationRowMapper.mapRow(resultSet, 1).isAllowed()).isTrue();

		when(resultSet.getBoolean("exists")).thenReturn(false);
		assertThat(actionValidationRowMapper.mapRow(resultSet, 1).isAllowed()).isFalse();
	}
}