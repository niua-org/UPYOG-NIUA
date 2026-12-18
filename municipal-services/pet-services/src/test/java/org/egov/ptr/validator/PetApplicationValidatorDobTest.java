package org.egov.ptr.validator;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.egov.ptr.models.PetRegistrationApplication;
import org.egov.ptr.models.PetRegistrationRequest;
import org.egov.ptr.util.MdmsUtil;
import org.egov.ptr.util.PTRConstants;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class PetApplicationValidatorDobTest {

	private final PetApplicationValidator validator = new PetApplicationValidator();

	@Test
	void validatePetApplication_doesNotRequireApplicantDob() {
		MdmsUtil mdmsUtil = mock(MdmsUtil.class);
		ReflectionTestUtils.setField(validator, "mdmsUtil", mdmsUtil);
		when(mdmsUtil.getAttributeValues(any(), any(), any(), any(), any(), any()))
				.thenThrow(new CustomException("MDMS_REACHED", "reached"));
		assertThatThrownBy(() -> validator.validatePetApplication(request(null)))
				.isInstanceOf(CustomException.class)
				.extracting(ex -> ((CustomException) ex).getCode())
				.isEqualTo("MDMS_REACHED");
	}

	@Test
	void validatePetApplication_rejectsNonIsoDob() {
		assertThatThrownBy(() -> validator.validatePetApplication(request("31/12/1990")))
				.isInstanceOf(CustomException.class)
				.extracting(ex -> ((CustomException) ex).getCode())
				.isEqualTo(PTRConstants.INVALID_APPLICANT_DOB);
	}

	@Test
	void validatePetApplication_rejectsFutureDob() {
		assertThatThrownBy(() -> validator.validatePetApplication(request(LocalDate.now().plusDays(1).toString())))
				.isInstanceOf(CustomException.class)
				.extracting(ex -> ((CustomException) ex).getCode())
				.isEqualTo(PTRConstants.INVALID_APPLICANT_DOB);
	}

	@Test
	void validatePetApplication_existingUuidDoesNotRequireDob() {
		MdmsUtil mdmsUtil = mock(MdmsUtil.class);
		ReflectionTestUtils.setField(validator, "mdmsUtil", mdmsUtil);
		when(mdmsUtil.getAttributeValues(any(), any(), any(), any(), any(), any()))
				.thenThrow(new CustomException("MDMS_REACHED", "reached"));
		PetRegistrationRequest request = request(null);
		request.getPetRegistrationApplications().get(0).setUserUuid("user-1");
		assertThatThrownBy(() -> validator.validatePetApplication(request))
				.isInstanceOf(CustomException.class)
				.extracting(ex -> ((CustomException) ex).getCode()).isEqualTo("MDMS_REACHED");
	}

	@Test
	void validatePetApplication_existingUuidStillRejectsInvalidDob() {
		PetRegistrationRequest request = request("31/12/1990");
		request.getPetRegistrationApplications().get(0).setUserUuid("user-1");
		assertThatThrownBy(() -> validator.validatePetApplication(request))
				.isInstanceOf(CustomException.class)
				.extracting(ex -> ((CustomException) ex).getCode()).isEqualTo(PTRConstants.INVALID_APPLICANT_DOB);
	}

	private PetRegistrationRequest request(String dob) {
		PetRegistrationApplication application = PetRegistrationApplication.builder().tenantId("pg.citya")
				.dob(dob).build();
		return PetRegistrationRequest.builder().petRegistrationApplications(List.of(application)).build();
	}
}
