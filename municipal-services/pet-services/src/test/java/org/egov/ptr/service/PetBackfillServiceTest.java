package org.egov.ptr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.ptr.models.PetBackfillResponse;
import org.egov.ptr.models.PetRegistrationApplication;
import org.egov.ptr.repository.builder.PetBackfillQueryBuilder;
import org.egov.ptr.user.mapper.UserAddressMapper;
import org.egov.ptr.user.service.UserIdentityResolutionService;
import org.egov.ptr.user.model.AddressV2;
import org.egov.ptr.util.PTRConstants;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class PetBackfillServiceTest {

	@Mock
	private JdbcTemplate jdbcTemplate;

	@Mock
	private UserIdentityResolutionService identityResolutionService;

	@Mock
	private UserAddressMapper userAddressMapper;

	private PetBackfillService service;
	private RequestInfo requestInfo;

	@BeforeEach
	void setUp() {
		service = new PetBackfillService(jdbcTemplate, identityResolutionService, userAddressMapper);
		User user = new User();
		requestInfo = new RequestInfo();
		requestInfo.setUserInfo(user);
	}

	@Test
	void backfillUpdatesUserReferenceAndReturnsProgress() {
		Map<String, Object> row = legacyRow();
		when(jdbcTemplate.queryForList(PetBackfillQueryBuilder.SELECT_LEGACY_APPLICATIONS, "", 10))
				.thenReturn(List.of(row));
		when(userAddressMapper.toUserInput(any(PetRegistrationApplication.class))).thenReturn(new User());
		when(identityResolutionService.resolveOrCreateUserUuid(eq(requestInfo), isNull(), any(User.class),
				isNull(), eq("pg.mohali"), eq(true))).thenReturn("user-1");
		when(jdbcTemplate.update(PetBackfillQueryBuilder.UPDATE_REFERENCES, "user-1", null, "registration-1",
				"user-1", null))
				.thenReturn(1);
		when(jdbcTemplate.queryForObject(PetBackfillQueryBuilder.COUNT_REMAINING, Integer.class)).thenReturn(0);

		PetBackfillResponse response = service.backfill(requestInfo, 10, null);

		assertThat(response.processedCount()).isEqualTo(1);
		assertThat(response.userUuidUpdatedCount()).isEqualTo(1);
		assertThat(response.addressIdUpdatedCount()).isZero();
		assertThat(response.failedRegistrationIds()).isEmpty();
		assertThat(response.lastRegistrationId()).isEqualTo("registration-1");
		assertThat(response.remainingCount()).isZero();
	}

	@Test
	void backfillKeepsUserReferenceWhenLegacyAddressCannotBeCreated() {
		Map<String, Object> row = legacyRow();
		row.put("address_row_id", "address-row-1");
		row.put("address_line_1", "Main road");
		when(jdbcTemplate.queryForList(PetBackfillQueryBuilder.SELECT_LEGACY_APPLICATIONS, "", 10))
				.thenReturn(List.of(row));
		when(userAddressMapper.toUserInput(any(PetRegistrationApplication.class))).thenReturn(new User());
		when(identityResolutionService.resolveOrCreateUserUuid(eq(requestInfo), isNull(), any(User.class),
				isNull(), eq("pg.mohali"), eq(true))).thenReturn("user-1");
		when(userAddressMapper.toAddressV2Input(any(), eq("pg.mohali"))).thenReturn(AddressV2.builder().build());
		when(identityResolutionService.resolveOrCreateAddressId(eq(requestInfo), isNull(), eq("user-1"),
				any(AddressV2.class), eq("pg.mohali"), eq(true))).thenThrow(new IllegalStateException("invalid address"));
		when(jdbcTemplate.update(PetBackfillQueryBuilder.UPDATE_REFERENCES, "user-1", null, "registration-1",
				"user-1", null))
				.thenReturn(1);
		when(jdbcTemplate.queryForObject(PetBackfillQueryBuilder.COUNT_REMAINING, Integer.class)).thenReturn(1);

		PetBackfillResponse response = service.backfill(requestInfo, 10, null);

		assertThat(response.userUuidUpdatedCount()).isEqualTo(1);
		assertThat(response.addressIdUpdatedCount()).isZero();
		assertThat(response.failedRegistrationIds()).isEmpty();
		assertThat(response.failedAddressRegistrationIds()).containsExactly("registration-1");
		assertThat(response.remainingCount()).isEqualTo(1);
		verify(jdbcTemplate).update(PetBackfillQueryBuilder.UPDATE_REFERENCES, "user-1", null, "registration-1",
				"user-1", null);
	}

	@Test
	void backfillDoesNotAttachUserWhenExistingAddressBelongsToAnotherUser() {
		Map<String, Object> row = legacyRow();
		row.put("address_id", 99L);
		when(jdbcTemplate.queryForList(PetBackfillQueryBuilder.SELECT_LEGACY_APPLICATIONS, "", 10))
				.thenReturn(List.of(row));
		when(userAddressMapper.toUserInput(any(PetRegistrationApplication.class))).thenReturn(new User());
		when(identityResolutionService.resolveOrCreateUserUuid(eq(requestInfo), isNull(), any(User.class),
				isNull(), eq("pg.mohali"), eq(true))).thenReturn("user-1");
		when(identityResolutionService.resolveOrCreateAddressId(eq(requestInfo), eq(99L), eq("user-1"),
				isNull(), eq("pg.mohali"), eq(true)))
				.thenThrow(new CustomException(PTRConstants.INVALID_ADDRESS_ID, "invalid address"));
		when(jdbcTemplate.queryForObject(PetBackfillQueryBuilder.COUNT_REMAINING, Integer.class)).thenReturn(1);

		PetBackfillResponse response = service.backfill(requestInfo, 10, null);

		assertThat(response.failedRegistrationIds()).containsExactly("registration-1");
		assertThat(response.userUuidUpdatedCount()).isZero();
		verify(jdbcTemplate, org.mockito.Mockito.never()).update(
				eq(PetBackfillQueryBuilder.UPDATE_REFERENCES), any(), any(), any(), any(), any());
	}

	private Map<String, Object> legacyRow() {
		Map<String, Object> row = new HashMap<>();
		row.put("registration_id", "registration-1");
		row.put("tenant_id", "pg.mohali");
		row.put("applicant_name", "Applicant");
		row.put("mobile_number", "9000000000");
		row.put("email_id", "applicant@example.com");
		return row;
	}
}
