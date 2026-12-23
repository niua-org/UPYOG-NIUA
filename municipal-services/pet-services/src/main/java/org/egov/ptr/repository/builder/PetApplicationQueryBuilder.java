package org.egov.ptr.repository.builder;

import org.apache.commons.lang3.StringUtils;
import org.egov.ptr.models.PetApplicationSearchCriteria;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.ObjectUtils;

import java.util.ArrayList;
import java.util.List;

/** Builds tenant-scoped PET application queries and distinct application counts. */
@Component
public class PetApplicationQueryBuilder {

	// This is to fetch distinct tenant ids for scheduler service to expire applications
	public static final String TENANTIDQUERY = "select distinct(tenantid) from eg_ptr_registration;";

	private static final String COUNT_WRAPPER = " SELECT COUNT(DISTINCT count_src.pid) FROM ( %s ) count_src";

	// Updated BASE_PTR_QUERY
	private static final String BASE_PTR_QUERY = " SELECT ptr.id as pid, ptr.tenantid as ptenantid, ptr.applicationnumber as papplicationnumber, "
			+ "ptr.applicantname as papplicantname, ptr.fathername as pfathername, ptr.mobileNumber as pmobileNumber, "
			+ "ptr.emailId as pemailId, ptr.applicationType as papplicationtype, ptr.validityDate as pvaliditydate, "
			+ "ptr.status as pstatus, ptr.expireFlag as pexpireflag, ptr.petToken as ppettoken, ptr.previousApplicationNumber as ppreviousapplicationnumber, ptr.propertyId as ppropertyId, ptr.user_uuid as puseruuid, ptr.address_id as paddressid, ptr.alternate_mobile_no as palternatemobileno, ptr.additional_info as padditionalinfo, "
			+ "ptr.createdby as pcreatedby, ptr.lastmodifiedby as plastmodifiedby, ptr.createdtime as pcreatedtime, ptr.lastmodifiedtime as plastmodifiedtime";

	// PET_SELECT_QUERY
	private static final String PET_SELECT_QUERY = ", pet.id as ptid, pet.petName as ptpetname, pet.petType as ptpettype, "
			+ "pet.breedType as ptbreedtype, pet.petAge as ptpetage, pet.petGender as ptpetgender, pet.clinicName as ptclinicname, "
			+ "pet.doctorName as ptdoctorname, pet.lastVaccineDate as ptlastvaccinedate, pet.petDetailsId as ptpetdetails, "
			+ "pet.vaccinationNumber as ptvaccinationnumber, pet.petColor as ptpetcolor, pet.adoptionDate as ptadoptiondate, "
			+ "pet.birthDate as ptbirthdate, pet.identificationMark as ptidentificationmark ,";

	// ADDRESS_SELECT_QUERY
	private static final String ADDRESS_SELECT_QUERY = " add.id as aid, add.tenantid as atenantid, add.doorno as adoorno, add.latitude as alatitude, "
			+ "add.longitude as alongitude, add.buildingname as abuildingname, add.addressid as aaddressid, add.addressnumber as aaddressnumber, "
			+ "add.type as atype, add.addressline1 as aaddressline1, add.addressline2 as aaddressline2, add.landmark as alandmark, "
			+ "add.street as astreet, add.city as acity, add.locality as alocality, add.pincode as apincode, add.detail as adetail, add.registrationid as aregistrationid ,";

	// DOCUMENTS_SELECT_QUERY
	private static final String DOCUMENTS_SELECT_QUERY = " doc.id as did, doc.tenantid as dtenantid, doc.documentType as documentType, "
			+ "doc.filestoreId as dfilestoreId, doc.documentUid as ddocumentUid, doc.active as dactive, doc.petApplicationId as dpetApplicationId ";

	// FROM_TABLES query
	private static final String FROM_TABLES = " FROM eg_ptr_registration ptr "
			+ "LEFT JOIN eg_ptr_address_archive add ON ptr.id = add.registrationid "
			+ "LEFT JOIN eg_ptr_petdetails pet on ptr.id = pet.petDetailsId "
			+ "LEFT JOIN eg_ptr_applicationdocuments doc on ptr.id = doc.petApplicationId ";

	private static final String ORDERBY_CREATEDTIME = " ORDER BY ptr.createdtime DESC, ptr.id DESC ";

	/**
	 * Builds the paginated application search query or its count variant.
	 *
	 * @param criteria filters and pagination for the search
	 * @param preparedStmtList receives the values for query placeholders
	 * @return SQL query for the requested search
	 */
	public String getPetApplicationSearchQuery(PetApplicationSearchCriteria criteria, List<Object> preparedStmtList) {
		StringBuilder filters = new StringBuilder();
		List<Object> filterParams = new ArrayList<>();
		appendSearchFilters(criteria, filters, filterParams);
		if (criteria.isCountCall()) {
			preparedStmtList.addAll(filterParams);
			return String.format(COUNT_WRAPPER, BASE_PTR_QUERY + FROM_TABLES + filters);
		}

		boolean paginated = criteria.getLimit() != null && criteria.getOffset() != null;
		StringBuilder query = new StringBuilder();
		if (paginated) {
			query.append(" WITH page_ids AS ( SELECT DISTINCT ptr.id, ptr.createdtime")
					.append(FROM_TABLES).append(filters).append(ORDERBY_CREATEDTIME)
					.append(" LIMIT ? OFFSET ? )");
			preparedStmtList.addAll(filterParams);
			preparedStmtList.add(criteria.getLimit());
			preparedStmtList.add(criteria.getOffset());
		}
		query.append(BASE_PTR_QUERY).append(PET_SELECT_QUERY).append(ADDRESS_SELECT_QUERY)
				.append(DOCUMENTS_SELECT_QUERY).append(FROM_TABLES);
		if (paginated) {
			query.append(" JOIN page_ids ON page_ids.id = ptr.id ");
		}
		query.append(filters);
		preparedStmtList.addAll(filterParams);
		query.append(ORDERBY_CREATEDTIME);
		return query.toString();
	}

	/**
	 * Appends all supported search filters and their parameter values.
	 *
	 * @param criteria search filters
	 * @param query query being built
	 * @param preparedStmtList receives values for query placeholders
	 */
	private void appendSearchFilters(PetApplicationSearchCriteria criteria, StringBuilder query,
			List<Object> preparedStmtList) {
		if (!ObjectUtils.isEmpty(criteria.getTenantId())) {
			addClauseIfRequired(query, preparedStmtList);
			query.append(" ptr.tenantid = ? ");
			preparedStmtList.add(criteria.getTenantId());
		}
		if (!ObjectUtils.isEmpty(criteria.getStatus())) {
			addClauseIfRequired(query, preparedStmtList);
			query.append(" ptr.status = ? ");
			preparedStmtList.add(criteria.getStatus());
		}
		if (!CollectionUtils.isEmpty(criteria.getIds())) {
			addClauseIfRequired(query, preparedStmtList);
			query.append(" ptr.id IN ( ").append(createQuery(criteria.getIds())).append(" ) ");
			addToPreparedStatement(preparedStmtList, criteria.getIds());
		}
		if (!ObjectUtils.isEmpty(criteria.getApplicationNumber())) {
			addClauseIfRequired(query, preparedStmtList);
			query.append(" ptr.applicationnumber = ? ");
			preparedStmtList.add(criteria.getApplicationNumber());
		}
		if (!ObjectUtils.isEmpty(criteria.getListOfApplicationNumbers())) {
			List<String> applicationNumbers = criteria.getListOfApplicationNumbers();
			addClauseIfRequired(query, preparedStmtList);
			query.append(" ptr.applicationnumber IN (")
					.append(createQuery(applicationNumbers))
					.append(")");
			addToPreparedStatement(preparedStmtList, applicationNumbers);
		}
		appendCitizenOwnerFilter(criteria, query, preparedStmtList);
		if (!ObjectUtils.isEmpty(criteria.getMobileNumber())) {
			addClauseIfRequired(query, preparedStmtList);
			if (CollectionUtils.isEmpty(criteria.getUserUuids())) {
				query.append(" ptr.mobilenumber = ? ");
				preparedStmtList.add(criteria.getMobileNumber());
			} else {
				query.append(" (ptr.mobilenumber = ? OR ptr.user_uuid IN (")
						.append(createQuery(criteria.getUserUuids())).append(")) ");
				preparedStmtList.add(criteria.getMobileNumber());
				addToPreparedStatement(preparedStmtList, criteria.getUserUuids());
			}
		}
		if (!ObjectUtils.isEmpty(criteria.getPetType())) {
			addClauseIfRequired(query, preparedStmtList);
			query.append(" LOWER(pet.pettype) = LOWER(?) ");
			preparedStmtList.add(criteria.getPetType());
		}
		if (!ObjectUtils.isEmpty(criteria.getBreedType())) {
			addClauseIfRequired(query, preparedStmtList);
			query.append(" LOWER(pet.breedtype) = LOWER(?) ");
			preparedStmtList.add(criteria.getBreedType());
		}
		if (!ObjectUtils.isEmpty(criteria.getFromDate())) {
			addClauseIfRequired(query, preparedStmtList);
			query.append(" ptr.createdtime >= CAST(? AS bigint) ");
			preparedStmtList.add(criteria.getFromDate());
		}
		if (!ObjectUtils.isEmpty(criteria.getToDate())) {
			addClauseIfRequired(query, preparedStmtList);
			query.append(" ptr.createdtime <= CAST(? AS bigint) ");
			preparedStmtList.add(criteria.getToDate());
		}
		if (!ObjectUtils.isEmpty(criteria.getValidityDate())) {
			addClauseIfRequired(query, preparedStmtList);
			query.append(" ptr.validitydate >= ? ");
			preparedStmtList.add(criteria.getValidityDate());
		}
	}

	/**
	 * Adds an owner predicate when a citizen search has been scoped to a user.
	 *
	 * @param criteria search criteria containing the authenticated owner UUID and mobile
	 * @param query query being built
	 * @param preparedStmtList receives the owner UUID parameters
	 */
	private void appendCitizenOwnerFilter(PetApplicationSearchCriteria criteria, StringBuilder query,
			List<Object> preparedStmtList) {
		if (StringUtils.isBlank(criteria.getCitizenOwnerUuid())) {
			return;
		}
		addClauseIfRequired(query, preparedStmtList);
		query.append(" (ptr.createdby = ? OR ptr.user_uuid = ?");
		preparedStmtList.add(criteria.getCitizenOwnerUuid());
		preparedStmtList.add(criteria.getCitizenOwnerUuid());
		if (StringUtils.isNotBlank(criteria.getCitizenOwnerMobile())) {
			query.append(" OR (ptr.user_uuid IS NULL AND ptr.mobilenumber = ?)");
			preparedStmtList.add(criteria.getCitizenOwnerMobile());
		}
		query.append(") ");
	}

	/**
	 * Appends a WHERE or AND keyword based on whether a filter has already been added.
	 *
	 * @param query query being built
	 * @param preparedStmtList values already added for preceding filters
	 */
	private void addClauseIfRequired(StringBuilder query, List<Object> preparedStmtList) {
		if (preparedStmtList.isEmpty()) {
			query.append(" WHERE ");
		} else {
			query.append(" AND ");
		}
	}

	/**
	 * Creates one parameter placeholder for each supplied value.
	 *
	 * @param ids values to bind
	 * @return comma-separated SQL placeholders
	 */
	private String createQuery(List<String> ids) {
		StringBuilder builder = new StringBuilder();
		int length = ids.size();
		for (int i = 0; i < length; i++) {
			builder.append(" ?");
			if (i != length - 1)
				builder.append(",");
		}
		return builder.toString();
	}

	/**
	 * Appends values in the same order as their query placeholders.
	 *
	 * @param preparedStmtList destination parameter list
	 * @param ids values to append
	 */
	private void addToPreparedStatement(List<Object> preparedStmtList, List<String> ids) {
		ids.forEach(id -> {
			preparedStmtList.add(id);
		});
	}
}