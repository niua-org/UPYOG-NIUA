// generated-by: generate_per_class_unit_tests.py
package org.egov.ptr.repository.rowmapper;

import org.junit.jupiter.api.BeforeEach;
import java.sql.ResultSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;

class PetApplicationRowMapperTest {

	private PetApplicationRowMapper subject;

	@BeforeEach
	void setUp() {
		subject = new PetApplicationRowMapper();
	}

	@Test
	void extractData_mapsAdditionalInfoJson() throws Exception {
		ResultSet rs = Mockito.mock(ResultSet.class);
		Mockito.when(rs.next()).thenReturn(true, false);
		Mockito.when(rs.getString("papplicationnumber")).thenReturn("PTR-1");
		Mockito.when(rs.getString("padditionalinfo")).thenReturn("{\"emailId\":\"encrypted-email\"}");
		Mockito.when(rs.getString("palternatemobileno")).thenReturn("encrypted-mobile");
		Mockito.when(rs.getString("did")).thenReturn(null);

		List<org.egov.ptr.models.PetRegistrationApplication> applications = subject.extractData(rs);

		assertThat(applications).hasSize(1);
		assertThat(applications.get(0).getAdditionalInfo()).containsExactly(Map.entry("emailId", "encrypted-email"));
		assertThat(applications.get(0).getAlternateMobileNo()).isEqualTo("encrypted-mobile");
	}
}
