package org.upyog.sv.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.egov.common.contract.request.RequestInfo;
import org.springframework.stereotype.Service;
import org.upyog.sv.constants.StreetVendingConstants;
import org.upyog.sv.util.EncryptionDecryptionUtil;
import org.upyog.sv.web.models.BankDetail;
import org.upyog.sv.web.models.StreetVendingDetail;
import org.upyog.sv.web.models.StreetVendingRequest;
import org.upyog.sv.web.models.VendorDetail;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class StreetVendingEncryptionService {

	private final EncryptionDecryptionUtil encryptionDecryptionUtil;

	public StreetVendingEncryptionService(EncryptionDecryptionUtil encryptionDecryptionUtil) {
		this.encryptionDecryptionUtil = encryptionDecryptionUtil;
	}

	/**
	 * Encrypts vendor details, bank details, and {@code additionalInfo.primaryVendor}
	 * independently so that zero-dependent applications still encrypt bank and primary-vendor PII.
	 *
	 * @param streetVendingRequest request containing the application to encrypt
	 * @return the encrypted {@link StreetVendingDetail}
	 */
	public StreetVendingDetail encryptObject(StreetVendingRequest streetVendingRequest) {
		StreetVendingDetail detail = streetVendingRequest.getStreetVendingDetail();
		List<VendorDetail> vendorDetails = detail.getVendorDetail();
		BankDetail bankDetail = detail.getBankDetail();

		if (vendorDetails != null && !vendorDetails.isEmpty()) {
			log.info("Applicant detail before encryption: {}", vendorDetails);
			// Use Collectors.toList() so the list stays mutable for downstream primary-vendor insertion
			List<VendorDetail> encryptedVendorDetails = vendorDetails.stream()
					.map(vendorDetail -> encryptionDecryptionUtil.encryptObject(vendorDetail,
							StreetVendingConstants.SV_APPLICANT_DETAIL_ENCRYPTION_KEY, VendorDetail.class))
					.collect(Collectors.toList());
			detail.setVendorDetail(encryptedVendorDetails);
		} else {
			log.warn("No Vendor Details available for encryption.");
		}

		// Encrypt bankDetail and additionalInfo.primaryVendor independently so zero-dependent apps are still protected
		if (bankDetail != null) {
			BankDetail encryptedBankDetail = encryptionDecryptionUtil.encryptObject(bankDetail,
					StreetVendingConstants.SV_APPLICANT_DETAIL_ENCRYPTION_KEY, BankDetail.class);
			detail.setBankDetail(encryptedBankDetail);
		}

		encryptPrimaryVendorAdditionalInfo(detail);

		return detail;
	}

	/**
	 * Decrypts vendor details, bank details, and {@code additionalInfo.primaryVendor}
	 * for a single {@link StreetVendingDetail}.
	 *
	 * @param streetVendingDetail application detail to decrypt
	 * @param requestInfo         caller request info for decryption authorization
	 * @return the decrypted {@link StreetVendingDetail}
	 */
	public StreetVendingDetail decryptObject(StreetVendingDetail streetVendingDetail, RequestInfo requestInfo) {
		if (streetVendingDetail == null) {
			log.warn("No StreetVendingDetail available for decryption.");
			return null;
		}

		List<VendorDetail> vendorDetails = streetVendingDetail.getVendorDetail();
		if (vendorDetails != null && !vendorDetails.isEmpty()) {
			log.info("Applicant detail before decryption: {}", vendorDetails);
			List<VendorDetail> decryptedDetail = encryptionDecryptionUtil.decryptObject(vendorDetails,
					StreetVendingConstants.SV_APPLICANT_DETAIL_PLAIN_DECRYPTION_KEY, VendorDetail.class, requestInfo);
			streetVendingDetail.setVendorDetail(decryptedDetail);
		}

		BankDetail bankDetail = streetVendingDetail.getBankDetail();
		if (bankDetail != null) {
			BankDetail decryptedBankDetail = encryptionDecryptionUtil.decryptObject(bankDetail,
					StreetVendingConstants.SV_APPLICANT_DETAIL_PLAIN_DECRYPTION_KEY, BankDetail.class, requestInfo);
			streetVendingDetail.setBankDetail(decryptedBankDetail);
		}

		decryptPrimaryVendorAdditionalInfo(streetVendingDetail, requestInfo);

		return streetVendingDetail;
	}

	/**
	 * Decrypts vendor details, bank details, and {@code additionalInfo.primaryVendor}
	 * for a list of {@link StreetVendingDetail} records.
	 *
	 * @param streetVendingDetails list of application details to decrypt
	 * @param requestInfo          caller request info for decryption authorization
	 * @return the decrypted list
	 */
	public List<StreetVendingDetail> decryptObject(List<StreetVendingDetail> streetVendingDetails,
			RequestInfo requestInfo) {
		if (streetVendingDetails == null || streetVendingDetails.isEmpty()) {
			log.warn("No StreetVendingDetails available for decryption.");
			return streetVendingDetails;
		}

		for (StreetVendingDetail detail : streetVendingDetails) {
			decryptObject(detail, requestInfo);
		}

		return streetVendingDetails;
	}

	@SuppressWarnings("unchecked")
	private void encryptPrimaryVendorAdditionalInfo(StreetVendingDetail detail) {
		if (detail == null || !(detail.getAdditionalInfo() instanceof Map)) {
			return;
		}
		Map<String, Object> additional = new LinkedHashMap<>((Map<String, Object>) detail.getAdditionalInfo());
		Object pvObj = additional.get("primaryVendor");
		if (!(pvObj instanceof Map)) {
			return;
		}
		VendorDetail pvVendor = mapToVendorDetail((Map<String, Object>) pvObj);
		VendorDetail encrypted = encryptionDecryptionUtil.encryptObject(pvVendor,
				StreetVendingConstants.SV_APPLICANT_DETAIL_ENCRYPTION_KEY, VendorDetail.class);
		additional.put("primaryVendor", vendorDetailToMap(encrypted));
		detail.setAdditionalInfo(additional);
	}

	@SuppressWarnings("unchecked")
	private void decryptPrimaryVendorAdditionalInfo(StreetVendingDetail detail, RequestInfo requestInfo) {
		if (detail == null || !(detail.getAdditionalInfo() instanceof Map)) {
			return;
		}
		Map<String, Object> additional = new LinkedHashMap<>((Map<String, Object>) detail.getAdditionalInfo());
		Object pvObj = additional.get("primaryVendor");
		if (!(pvObj instanceof Map)) {
			return;
		}
		VendorDetail pvVendor = mapToVendorDetail((Map<String, Object>) pvObj);
		VendorDetail decrypted = encryptionDecryptionUtil.decryptObject(pvVendor,
				StreetVendingConstants.SV_APPLICANT_DETAIL_PLAIN_DECRYPTION_KEY, VendorDetail.class, requestInfo);
		additional.put("primaryVendor", vendorDetailToMap(decrypted));
		detail.setAdditionalInfo(additional);
	}

	private VendorDetail mapToVendorDetail(Map<String, Object> pv) {
		VendorDetail vendor = new VendorDetail();
		if (pv.get("name") != null) vendor.setName(pv.get("name").toString());
		if (pv.get("fatherName") != null) vendor.setFatherName(pv.get("fatherName").toString());
		if (pv.get("dob") != null) vendor.setDob(pv.get("dob").toString());
		if (pv.get("gender") != null && !pv.get("gender").toString().isEmpty()) {
			vendor.setGender(pv.get("gender").toString().charAt(0));
		}
		if (pv.get("emailId") != null) vendor.setEmailId(pv.get("emailId").toString());
		if (pv.get("alternateMobileNo") != null) vendor.setMobileNo(pv.get("alternateMobileNo").toString());
		if (pv.get("userCategory") != null) vendor.setUserCategory(pv.get("userCategory").toString());
		if (pv.get("specialCategory") != null) vendor.setSpecialCategory(pv.get("specialCategory").toString());
		return vendor;
	}

	private Map<String, Object> vendorDetailToMap(VendorDetail vendor) {
		Map<String, Object> pv = new LinkedHashMap<>();
		if (vendor == null) {
			return pv;
		}
		if (vendor.getName() != null) pv.put("name", vendor.getName());
		if (vendor.getFatherName() != null) pv.put("fatherName", vendor.getFatherName());
		if (vendor.getDob() != null) pv.put("dob", vendor.getDob());
		if (vendor.getGender() != null) pv.put("gender", vendor.getGender().toString());
		if (vendor.getEmailId() != null) pv.put("emailId", vendor.getEmailId());
		if (vendor.getMobileNo() != null) pv.put("alternateMobileNo", vendor.getMobileNo());
		if (vendor.getUserCategory() != null) pv.put("userCategory", vendor.getUserCategory());
		if (vendor.getSpecialCategory() != null) pv.put("specialCategory", vendor.getSpecialCategory());
		return pv;
	}
}
