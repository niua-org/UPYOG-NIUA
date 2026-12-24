// generated-by: generate_per_class_unit_tests.py
package org.egov.ptr.repository.rowmapper;

import java.sql.ResultSet;
import java.util.List;
import java.util.Map;

import org.egov.ptr.models.PetRegistrationApplication;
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

		List<PetRegistrationApplication> applications = subject.extractData(rs);

		assertThat(applications).hasSize(1);
		assertThat(applications.get(0).getAdditionalInfo()).containsExactly(Map.entry("emailId", "encrypted-email"));
		assertThat(applications.get(0).getAlternateMobileNo()).isEqualTo("encrypted-mobile");
	}

	@Test
	void extractData_preservesAddressCoordinatesAndNulls() throws Exception {
		ResultSet rs = Mockito.mock(ResultSet.class);
		Mockito.when(rs.next()).thenReturn(true, true, false);
		Mockito.when(rs.getString("papplicationnumber")).thenReturn("PTR-1", "PTR-2");
		Mockito.when(rs.getString("aid")).thenReturn("a-1", "a-2");
		Mockito.when(rs.getString("aregistrationid")).thenReturn("p-1", "p-2");
		Mockito.when(rs.getObject("alatitude", Double.class)).thenReturn(31.6, null);
		Mockito.when(rs.getObject("alongitude", Double.class)).thenReturn(74.8, null);

		List<PetRegistrationApplication> applications = subject.extractData(rs);

		assertThat(applications).hasSize(2);
		assertThat(applications.get(0).getAddress().getRegistrationId()).isEqualTo("p-1");
		assertThat(applications.get(0).getAddress().getLatitude()).isEqualTo(31.6);
		assertThat(applications.get(0).getAddress().getLongitude()).isEqualTo(74.8);
		assertThat(applications.get(1).getAddress().getRegistrationId()).isEqualTo("p-2");
		assertThat(applications.get(1).getAddress().getLatitude()).isNull();
		assertThat(applications.get(1).getAddress().getLongitude()).isNull();
		assertThat(applications.get(1).getAddress().getDetail()).isNull();
	}

	@Test
	void extractData_leavesNewApplicationAddressNullForEgovUserEnrichment() throws Exception {
		ResultSet rs = Mockito.mock(ResultSet.class);
		Mockito.when(rs.next()).thenReturn(true, false);
		Mockito.when(rs.getString("papplicationnumber")).thenReturn("PTR-1");

		List<PetRegistrationApplication> applications = subject.extractData(rs);

		assertThat(applications.get(0).getAddress()).isNull();
	}
}
