package org.egov.ptr.repository.rowmapper;

import digit.models.coremodels.user.AddressV2;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.ptr.models.*;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.io.IOException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * RowMapper class responsible for mapping result set data to PetRegistrationApplication objects.
 */
@Component
public class PetApplicationRowMapper implements ResultSetExtractor<List<PetRegistrationApplication>> {

	private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

	/**
	 * Extracts data from the ResultSet and maps it to a list of PetRegistrationApplication objects.
	 *
	 * @param rs The ResultSet containing database query results.
	 * @return A list of mapped PetRegistrationApplication objects.
	 * @throws SQLException If an SQL error occurs.
	 * @throws DataAccessException If a data access error occurs.
	 */
	public List<PetRegistrationApplication> extractData(ResultSet rs) throws SQLException, DataAccessException {

		Map<String, PetRegistrationApplication> petRegistrationApplicationMap = new LinkedHashMap<>();
		while (rs.next()) {
			String uuid = rs.getString("papplicationnumber");
			PetRegistrationApplication petRegistrationApplication = petRegistrationApplicationMap.get(uuid);

			if (petRegistrationApplication == null) {

				Long lastModifiedTime = rs.getLong("plastModifiedTime");
				if (rs.wasNull()) {
					lastModifiedTime = null;
				}
// Creating audit details for the application
				AuditDetails auditdetails = AuditDetails.builder().createdBy(rs.getString("pcreatedBy"))
						.createdTime(rs.getLong("pcreatedTime")).lastModifiedBy(rs.getString("plastModifiedBy"))
						.lastModifiedTime(lastModifiedTime).build();
				// Mapping pet details from the result set
				PetDetails petdetails = PetDetails.builder()
					    .id(rs.getString("ptid"))
					    .petName(rs.getString("ptpetname"))
					    .petType(rs.getString("ptpettype"))
					    .breedType(rs.getString("ptbreedtype"))
					    .clinicName(rs.getString("ptclinicname"))
					    .doctorName(rs.getString("ptdoctorname"))
					    .lastVaccineDate(rs.getString("ptlastvaccinedate"))
					    .vaccinationNumber(rs.getString("ptvaccinationnumber"))
					    .petAge(rs.getString("ptpetage"))
					    .petGender(rs.getString("ptpetgender"))
					    .petColor(rs.getString("ptpetcolor"))
					    .adoptionDate(rs.getLong("ptadoptiondate"))  
					    .birthDate(rs.getLong("ptbirthdate"))        
					    .identificationMark(rs.getString("ptidentificationmark"))
					    .build();
				// Creating a new PetRegistrationApplication object
					petRegistrationApplication = PetRegistrationApplication.builder()
					    .applicationNumber(rs.getString("papplicationnumber"))
					    .tenantId(rs.getString("ptenantid"))
					    .id(rs.getString("pid"))
					    .applicantName(rs.getString("papplicantname"))
					    .fatherName(rs.getString("pfathername"))
					    .emailId(rs.getString("pemailid"))
					    .mobileNumber(rs.getString("pmobilenumber"))
					    .applicationType(rs.getString("papplicationtype"))
					    .validityDate(rs.getLong("pvaliditydate"))  
					    .status(rs.getString("pstatus"))
					    .expireFlag(rs.getBoolean("pexpireflag"))
					    .petToken(rs.getString("ppettoken"))
					    .previousApplicationNumber(rs.getString("ppreviousapplicationnumber"))
					    .propertyId(rs.getString("ppropertyid"))
					    .userUuid(rs.getString("puseruuid"))
					    .addressId(getNullableLong(rs, "paddressid"))
					    .alternateMobileNo(rs.getString("palternatemobileno"))
					    .additionalInfo(parseAdditionalInfo(rs.getString("padditionalinfo")))
					    .petDetails(petdetails)
					    .auditDetails(auditdetails)
					    .build();

				addDocToPetApplication(rs, petRegistrationApplication);

			} else {
				addDocToPetApplication(rs, petRegistrationApplication);
			}
			addPetRegistrationDetails(rs, petRegistrationApplication);
			petRegistrationApplicationMap.put(uuid, petRegistrationApplication);
		}
		return new ArrayList<>(petRegistrationApplicationMap.values());
	}

	/** Parses application-only JSONB contact data without silently discarding invalid data. */
	private Map<String, Object> parseAdditionalInfo(String json) throws SQLException {
		if (json == null || json.isBlank()) {
			return null;
		}
		try {
			return OBJECT_MAPPER.readValue(json, new TypeReference<Map<String, Object>>() {});
		} catch (IOException ex) {
			throw new SQLException("Failed to parse eg_ptr_registration.additional_info JSON", ex);
		}
	}

	/** Reads a SQL nullable bigint while preserving null instead of JDBC's zero default. */
	private Long getNullableLong(ResultSet rs, String column) throws SQLException {
		long value = rs.getLong(column);
		return rs.wasNull() ? null : value;
	}

	/**
	 * Adds additional pet registration details to the application.
	 */
	private void addPetRegistrationDetails(ResultSet rs, PetRegistrationApplication petRegistrationApplication)
			throws SQLException {
		addAddressToApplication(rs, petRegistrationApplication);
	}

	/**
	 * Maps address details from the result set to the application object.
	 */
	private void addAddressToApplication(ResultSet rs, PetRegistrationApplication petRegistrationApplication)
			throws SQLException {
		if (rs.getString("aid") == null) {
			return;
		}
		String rawAddressId = rs.getString("aaddressid");
		Long parsedAddressId = null;
		if (rawAddressId != null) {
			try {
				parsedAddressId = Long.valueOf(rawAddressId);
			} catch (NumberFormatException ignored) {
				parsedAddressId = null;
			}
		}
		String addrNum = rs.getString("aaddressnumber");
		String doorNo = rs.getString("adoorno");
		String houseNumber = org.apache.commons.lang3.StringUtils.isNotBlank(addrNum) ? addrNum : doorNo;
		AddressV2 address = AddressV2.builder().id(parsedAddressId).uuid(rs.getString("aid")).tenantId(rs.getString("atenantid"))
				.houseNumber(houseNumber).latitude(rs.getObject("alatitude", Double.class))
				.longitude(rs.getObject("alongitude", Double.class)).houseName(rs.getString("abuildingname"))
				.addressType(rs.getString("atype")).address(rs.getString("aaddressline1"))
				.address2(rs.getString("aaddressline2")).landmark(rs.getString("alandmark"))
				.streetName(rs.getString("astreet")).city(rs.getString("acity")).pinCode(rs.getString("apincode"))
				.build();

		petRegistrationApplication.setAddress(address);
	}

	/**
	 * Adds document details to the PetRegistrationApplication if they are not already present.
	 */
	private void addDocToPetApplication(ResultSet rs, PetRegistrationApplication petApplication) throws SQLException {
		String docId = rs.getString("did");
		List<Document> docs = petApplication.getDocuments();

		if (docId == null)
			return;

		if (!CollectionUtils.isEmpty(docs))
			for (Document doc : docs) {
				if (doc.getId().equals(docId))
					return;
			}

		Document doc = Document.builder().documentType(rs.getString("documentType"))
				.filestoreId(rs.getString("dfilestoreId")).documentUid(rs.getString("ddocumentUid")).id(docId).build();

		petApplication.addDocumentsItem(doc);
	}
}