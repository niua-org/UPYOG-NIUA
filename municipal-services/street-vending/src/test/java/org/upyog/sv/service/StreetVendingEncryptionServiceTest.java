package org.upyog.sv.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.junit.jupiter.api.Test;
import org.upyog.sv.constants.StreetVendingConstants;
import org.upyog.sv.util.EncryptionDecryptionUtil;
import org.upyog.sv.web.models.BankDetail;
import org.upyog.sv.web.models.StreetVendingDetail;
import org.upyog.sv.web.models.StreetVendingRequest;
import org.upyog.sv.web.models.VendorDetail;

class StreetVendingEncryptionServiceTest {

	@Test
	void encryptAndDecrypt_zeroDependents_stillEncryptsAndDecryptsBankDetailAndPrimaryVendor() {
		EncryptionDecryptionUtil stubUtil = new EncryptionDecryptionUtil(null) {
			@Override
			@SuppressWarnings("unchecked")
			public <T> T encryptObject(Object objectToEncrypt, String key, Class<T> classType) {
				assertEquals(StreetVendingConstants.SV_APPLICANT_DETAIL_ENCRYPTION_KEY, key);
				if (classType == BankDetail.class) {
					return (T) BankDetail.builder().accountNumber("ENC_ACC").ifscCode("ENC_IFSC").build();
				}
				if (classType == VendorDetail.class) {
					return (T) VendorDetail.builder()
							.name("ENC_NAME").fatherName("ENC_FATHER").mobileNo("ENC_MOB").build();
				}
				return null;
			}

			@Override
			@SuppressWarnings("unchecked")
			public <E, T> T decryptObject(Object objectToDecrypt, String key, Class<E> classType,
					RequestInfo requestInfo) {
				assertEquals(StreetVendingConstants.SV_APPLICANT_DETAIL_PLAIN_DECRYPTION_KEY, key);
				if (classType == BankDetail.class) {
					return (T) BankDetail.builder().accountNumber("1234567890").ifscCode("SBIN0001234").build();
				}
				if (classType == VendorDetail.class) {
					return (T) VendorDetail.builder()
							.name("Ravi").fatherName("Mohan").mobileNo("9999999999").build();
				}
				return null;
			}
		};

		StreetVendingEncryptionService service = new StreetVendingEncryptionService(stubUtil);

		BankDetail plainBank = BankDetail.builder().accountNumber("1234567890").ifscCode("SBIN0001234").build();
		Map<String, Object> pv = new LinkedHashMap<>();
		pv.put("name", "Ravi");
		pv.put("fatherName", "Mohan");
		pv.put("alternateMobileNo", "9999999999");
		Map<String, Object> additionalInfo = new LinkedHashMap<>();
		additionalInfo.put("primaryVendor", pv);

		StreetVendingDetail detail = StreetVendingDetail.builder()
				.vendorDetail(Collections.emptyList())
				.bankDetail(plainBank)
				.additionalInfo(additionalInfo)
				.build();
		StreetVendingRequest request = StreetVendingRequest.builder()
				.requestInfo(new RequestInfo())
				.streetVendingDetail(detail)
				.build();

		StreetVendingDetail encrypted = service.encryptObject(request);
		assertEquals("ENC_ACC", encrypted.getBankDetail().getAccountNumber());
		assertEquals("ENC_IFSC", encrypted.getBankDetail().getIfscCode());
		@SuppressWarnings("unchecked")
		Map<String, Object> encPvMap = (Map<String, Object>) ((Map<String, Object>) encrypted.getAdditionalInfo())
				.get("primaryVendor");
		assertNotNull(encPvMap);
		assertEquals("ENC_NAME", encPvMap.get("name"));
		assertEquals("ENC_MOB", encPvMap.get("alternateMobileNo"));

		StreetVendingDetail decrypted = service.decryptObject(encrypted, new RequestInfo());
		assertEquals("1234567890", decrypted.getBankDetail().getAccountNumber());
		@SuppressWarnings("unchecked")
		Map<String, Object> decPvMap = (Map<String, Object>) ((Map<String, Object>) decrypted.getAdditionalInfo())
				.get("primaryVendor");
		assertEquals("Ravi", decPvMap.get("name"));
		assertEquals("9999999999", decPvMap.get("alternateMobileNo"));
	}
}
