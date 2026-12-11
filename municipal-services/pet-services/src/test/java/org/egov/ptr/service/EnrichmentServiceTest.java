package org.egov.ptr.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.List;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.ptr.config.PetConfiguration;
import org.egov.ptr.models.PetDetails;
import org.egov.ptr.models.PetRegistrationApplication;
import org.egov.ptr.models.PetRegistrationRequest;
import org.egov.ptr.util.CommonUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EnrichmentServiceTest {

	@Mock
	private PetConfiguration config;
	@Mock
	private CommonUtils commonUtils;

	@InjectMocks
	private EnrichmentService enrichmentService;

	@BeforeEach
	void setUp() {
		when(config.getPetIdGenName()).thenReturn("pet.applicationnumber");
		when(config.getPetIdGenFormat()).thenReturn("PTR-[cy:yyyy]-[seq)");
		when(commonUtils.getIdList(any(), anyString(), anyString(), anyString(), anyInt()))
				.thenReturn(List.of("PTR-2026-00001"));
		when(commonUtils.calculateNextMarch31InEpoch()).thenReturn(1_700_000_000L);
	}

	@Test
	void enrichPetApplication_nullAddress_doesNotThrow() {
		User user = User.builder().uuid("caller").build();
		PetRegistrationApplication application = PetRegistrationApplication.builder().tenantId("pg.citya")
				.applicationType("NEW_PET_APPLICATION")
				.petDetails(PetDetails.builder().petType("Dog").breedType("Lab").build()).address(null).build();
		PetRegistrationRequest request = PetRegistrationRequest.builder()
				.requestInfo(RequestInfo.builder().userInfo(user).build())
				.petRegistrationApplications(List.of(application)).build();

		assertThatCode(() -> enrichmentService.enrichPetApplication(request)).doesNotThrowAnyException();
	}
}