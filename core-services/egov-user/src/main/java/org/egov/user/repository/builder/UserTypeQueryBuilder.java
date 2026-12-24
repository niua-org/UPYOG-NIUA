/*
 * eGov suite of products aim to improve the internal efficiency,transparency,
 *    accountability and the service delivery of the government  organizations.
 *
 *     Copyright (C) <2015>  eGovernments Foundation
 *
 *     The updated version of eGov suite of products as by eGovernments Foundation
 *     is available at http://www.egovernments.org
 *
 *     This program is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     any later version.
 *
 *     This program is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program. If not, see http://www.gnu.org/licenses/ or
 *     http://www.gnu.org/licenses/gpl.html .
 *
 *     In addition to the terms of the GPL license to be adhered to in using this
 *     program, the following additional terms are to be complied with:
 *
 *         1) All versions of this program, verbatim or modified must carry this
 *            Legal Notice.
 *
 *         2) Any misrepresentation of the origin of the material is prohibited. It
 *            is required that all modified versions of this material be marked in
 *            reasonable ways as different from the original version.
 *
 *         3) This license does not grant any rights to any user of the program
 *            with regards to rights under trademark law for use of the trade names
 *            or trademarks of eGovernments Foundation.
 *
 *   In case of any queries, you can reach eGovernments Foundation at contact@egovernments.org.
 */
package org.egov.user.repository.builder;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.user.domain.model.UserSearchCriteria;
import org.egov.user.domain.service.utils.UserConstants;
import org.egov.user.persistence.repository.RoleRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.egov.user.config.UserConfiguration;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import static java.util.Objects.isNull;
import static org.springframework.util.CollectionUtils.isEmpty;

/**
 * SQL query builder component for generating dynamic SELECT, INSERT, and UPDATE statements
 * against the {@code eg_user} table, including role and address joins and pagination.
 */
@Component
@Slf4j
public class UserTypeQueryBuilder {

    private final UserConfiguration userConfiguration;

    public UserTypeQueryBuilder(UserConfiguration userConfiguration) {
        this.userConfiguration = userConfiguration;
    }

    private static final String SELECT_USER_QUERY = "SELECT userdata.title, userdata.salutation, userdata.dob, userdata.locale, userdata.username, userdata" +
    		".password, userdata.pwdexpirydate,  userdata.mobilenumber, userdata.altcontactnumber, userdata.emailid, userdata.createddate, userdata" +
            ".lastmodifieddate,  userdata.createdby,userdata.digilockerid, userdata.lastmodifiedby, userdata.active, userdata.name, userdata.gender, userdata.pan, userdata.aadhaarnumber, userdata" +
            ".type,  userdata.version, userdata.guardian, userdata.guardianrelation, userdata.signature, userdata.accountlocked, userdata.accountlockeddate, userdata" +
            ".bloodgroup, userdata.photo, userdata.identificationmark,  userdata.tenantid, userdata.id, userdata.uuid, userdata.alternatemobilenumber, " +
            "userdata.father_name, userdata.mother_name, userdata.spouse_name, userdata.caste, userdata.is_specially_abled, userdata.is_identity_verified, userdata.identity_verified_date, userdata.identity_verified_source, userdata.last_resync_date, userdata.editted_count, userdata.last_login_method, " +
            "addr.id as addr_id, addr.type as " +
            "addr_type, addr .address as addr_address,  addr.city as addr_city, addr.pincode as addr_pincode, addr" +
            ".tenantid as " +
            "addr_tenantid, addr.userid as addr_userid, ur.role_code as role_code, ur.role_tenantid as role_tenantid \n" +
            "\tFROM eg_user userdata LEFT OUTER JOIN eg_user_address addr ON userdata.id = addr.userid AND LOWER(addr.status) = 'active' LEFT OUTER JOIN eg_userrole_v1 ur ON userdata.id = ur.user_id AND userdata.tenantid = ur.user_tenantid  ";
			

    private static final String PAGINATION_WRAPPER = "SELECT * FROM " +
            "(SELECT *, DENSE_RANK() OVER (ORDER BY id) offset_ FROM " +
            "({baseQuery})" +
            " result) result_offset " +
            "WHERE offset_ > ? AND offset_ <= ?";

    public static final String SELECT_NEXT_SEQUENCE_USER = "select nextval('seq_eg_user')";

    public static final String SELECT_FAILED_ATTEMPTS_BY_USER_SQL = "select user_uuid, ip, attempt_date, active from " +
            "eg_user_login_failed_attempts WHERE user_uuid = :user_uuid AND attempt_date >= :attempt_date AND active " +
            "= 'true' ";

    public static final String INSERT_FAILED_ATTEMPTS_SQL = " INSERT INTO eg_user_login_failed_attempts (user_uuid, " +
            "ip, attempt_date, active) VALUES ( :user_uuid, :ip , :attempt_date, :active ) ";

    public static final String UPDATE_FAILED_ATTEMPTS_SQL = " UPDATE eg_user_login_failed_attempts SET active = " +
            "'false' WHERE user_uuid = :user_uuid";

    public static final String INSERT_USER_SQL = "insert into eg_user (id,uuid,digilockerid,tenantid,salutation,dob,locale,username,password,pwdexpirydate,mobilenumber,altcontactnumber,emailid,active,name,gender,pan,aadhaarnumber,"
            + "type,guardian,guardianrelation,signature,accountlocked,bloodgroup,photo,identificationmark,createddate,lastmodifieddate,createdby,lastmodifiedby,alternatemobilenumber,"
            + "father_name,mother_name,spouse_name,caste,is_specially_abled,is_identity_verified,identity_verified_date,identity_verified_source,last_resync_date,editted_count,last_login_method) values (:id,:uuid,:digilockerid,:tenantid,:salutation,"
            + ":dob,:locale,:username,:password,:pwdexpirydate,:mobilenumber,:altcontactnumber,:emailid,:active,:name,:gender,:pan,:aadhaarnumber,:type,:guardian,:guardianrelation,:signature,"
            + ":accountlocked,:bloodgroup,:photo,:identificationmark,:createddate,:lastmodifieddate,:createdby,:lastmodifiedby,:alternatemobilenumber,"
            + ":father_name,:mother_name,:spouse_name,:caste,:is_specially_abled,:is_identity_verified,:identity_verified_date,:identity_verified_source,:last_resync_date,:editted_count,:last_login_method) ";

    public static final String UPDATE_DIGILOCKER_ID_SQL = "update eg_user set digilockerid=:DigilockerID, is_identity_verified=:IsIdentityVerified, identity_verified_date=:IdentityVerifiedDate, identity_verified_source=:IdentityVerifiedSource where id=:id";

    public static final String UPDATE_LAST_LOGIN_METHOD_SQL = "update eg_user set last_login_method=:lastLoginMethod where id=:id";

    public static final String UPDATE_USER_SQL = "update eg_user set salutation=:Salutation,dob=:Dob,locale=:Locale,password=:Password,pwdexpirydate=:PasswordExpiryDate,mobilenumber=:MobileNumber,altcontactnumber=:AltContactNumber,emailid=:EmailId,active=:Active,name=:Name,gender=:Gender,pan=:Pan,aadhaarnumber=:AadhaarNumber,"
            + "type=:Type,guardian=:Guardian,guardianrelation=:GuardianRelation,signature=:Signature,"
            + "accountlocked=:AccountLocked, accountlockeddate=:AccountLockedDate, bloodgroup=:BloodGroup,"
            + "photo=:Photo, identificationmark=:IdentificationMark,lastmodifieddate=:LastModifiedDate,"
            + "lastmodifiedby=:LastModifiedBy, alternatemobilenumber=:alternatemobilenumber, digilockerid=:DigilockerID,"
            + "father_name=:FatherName, mother_name=:MotherName, spouse_name=:SpouseName, caste=:Caste, is_specially_abled=:IsSpeciallyAbled, is_identity_verified=:IsIdentityVerified, identity_verified_date=:IdentityVerifiedDate, identity_verified_source=:IdentityVerifiedSource, last_resync_date=:LastResyncDate, editted_count=:EdittedCount, last_login_method=:LastLoginMethod where id = :id or uuid = :uuid or (username=:username and tenantid=:tenantid and type=:type)";

    public static final String USER_PRESENT_BY_USERNAME_AND_TENANT_SQL = "select count(*) from eg_user where username =:userName and tenantId =:tenantId and type = :userType ";

    public static final String SELECT_USER_ID_BY_UUID_SQL = "select id from eg_user where uuid = :uuid";

    public static final String SELECT_TENANT_ID_BY_USER_ID_SQL = "select tenantid from eg_user where id = :id";

    public static final String SELECT_TENANT_ID_BY_UUID_SQL = "select tenantid from eg_user where uuid = :uuid";

    public static final String SELECT_UUID_BY_USER_ID_SQL = "select uuid from eg_user where id = :id";

    private static final String SELECT_USER_ROLE_QUERY = "SELECT distinct(user_id) from eg_userrole_v1 ur";

    /**
     * Sortable eg_user columns: every column in SELECT_USER_QUERY except password, pan,
     * aadhaarnumber, signature and photo. Those are deliberately excluded — ordering by a
     * sensitive column leaks the relative order of stored values (an extraction oracle in
     * deployments without field-level encryption), bypassing response masking.
     */
    private static final Set<String> ALLOWED_SORT_COLUMNS = new HashSet<>(Arrays.asList(
            "id", "uuid", "tenantid", "username", "name", "gender", "type", "active", "title", "salutation",
            "mobilenumber", "countrycode", "alternatemobilenumber", "altcontactnumber", "emailid", "locale", "dob",
            "pwdexpirydate", "version", "guardian", "guardianrelation", "accountlocked", "accountlockeddate",
            "bloodgroup", "identificationmark", "createddate", "lastmodifieddate", "createdby", "lastmodifiedby"));

    // Below is the query to bring the user details along with the addresses and roles part of V2 api endpoints
    private static final String SELECT_USER_QUERY_V2 = "SELECT userdata.title, userdata.salutation, userdata.dob, userdata.locale, userdata.username, userdata" +
            ".password, userdata.pwdexpirydate,  userdata.mobilenumber, userdata.altcontactnumber, userdata.emailid, userdata.createddate, userdata" +
            ".lastmodifieddate,  userdata.createdby, userdata.digilockerid, userdata.lastmodifiedby, userdata.active, userdata.name, userdata.gender, userdata.pan, userdata.aadhaarnumber, userdata" +
            ".type,  userdata.version, userdata.guardian, userdata.guardianrelation, userdata.signature, userdata.accountlocked, userdata.accountlockeddate, userdata" +
            ".bloodgroup, userdata.photo, userdata.identificationmark,  userdata.tenantid, userdata.id, userdata.uuid, userdata.alternatemobilenumber, " +
            "userdata.father_name, userdata.mother_name, userdata.spouse_name, userdata.caste, userdata.is_specially_abled, userdata.is_identity_verified, userdata.identity_verified_date, userdata.identity_verified_source, userdata.last_resync_date, userdata.editted_count, userdata.last_login_method, " +
            "addr.id as addr_id, addr.type as " +
            "addr_type, addr .address as addr_address,  addr.city as addr_city, addr.pincode as addr_pincode, addr" +
            ".tenantid as " +
            "addr_tenantid, addr.userid as addr_userid, ur.role_code as role_code, ur.role_tenantid as role_tenantid, \n" +
            // below are the additional columns added for V2 in the address table
            "addr.address2 as addr_address2, addr.houseNumber as addr_houseNumber, addr.houseName as addr_houseName, addr.streetName as addr_streetName, addr.landmark as addr_landmark, addr.locality as addr_locality, addr.ward as addr_ward, addr.latitude as addr_latitude, addr.longitude as addr_longitude, addr.filestore_id as addr_filestore_id, addr.user_uuid as addr_user_uuid, addr.status as addr_status, addr.additional_info as addr_additional_info" +
            "\tFROM eg_user userdata LEFT OUTER JOIN eg_user_address addr ON userdata.id = addr.userid AND LOWER(addr.status) = 'active' LEFT OUTER JOIN eg_userrole_v1 ur ON userdata.id = ur.user_id AND userdata.tenantid = ur.user_tenantid  ";

    // Below is the query to bring the user details along with the addresses and roles part of V2 api endpoints without address
    private static final String SELECT_USER_QUERY_V2_NO_ADDRESS = "SELECT userdata.title, userdata.salutation, userdata.dob, userdata.locale, userdata.username, userdata" +
            ".password, userdata.pwdexpirydate,  userdata.mobilenumber, userdata.altcontactnumber, userdata.emailid, userdata.createddate, userdata" +
            ".lastmodifieddate,  userdata.createdby, userdata.digilockerid, userdata.lastmodifiedby, userdata.active, userdata.name, userdata.gender, userdata.pan, userdata.aadhaarnumber, userdata" +
            ".type,  userdata.version, userdata.guardian, userdata.guardianrelation, userdata.signature, userdata.accountlocked, userdata.accountlockeddate, userdata" +
            ".bloodgroup, userdata.photo, userdata.identificationmark,  userdata.tenantid, userdata.id, userdata.uuid, userdata.alternatemobilenumber," +
            "userdata.father_name, userdata.mother_name, userdata.spouse_name, userdata.caste, userdata.is_specially_abled, userdata.is_identity_verified, userdata.identity_verified_date, userdata.identity_verified_source, userdata.last_resync_date, userdata.editted_count, userdata.last_login_method, " +
            " ur.role_code as role_code, ur.role_tenantid as role_tenantid \n" +
            "\tFROM eg_user userdata LEFT OUTER JOIN eg_userrole_v1 ur ON userdata.id = ur.user_id AND userdata.tenantid = ur.user_tenantid  ";
    /**
     * Builds the main SQL select query for searching users without full address expansion.
     *
     * @param userSearchCriteria search filters
     * @param preparedStatementValues list to accumulate positional query parameter bindings
     * @return constructed SQL query string
     */
    @SuppressWarnings("rawtypes")
    public String getQuery(final UserSearchCriteria userSearchCriteria, final List preparedStatementValues) {
        StringBuilder selectQuery = new StringBuilder(SELECT_USER_QUERY_V2_NO_ADDRESS);
        addWhereClause(selectQuery, preparedStatementValues, userSearchCriteria);

        addOrderByClause(selectQuery, userSearchCriteria);
        return addPagingClause(selectQuery, preparedStatementValues, userSearchCriteria);
    }

    /**
     * Builds the SQL select query for retrieving user role mappings.
     *
     * @param userSearchCriteria search filters
     * @param preparedStatementValues list to accumulate positional query parameter bindings
     * @return constructed SQL query string
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public String getQueryUserRoleSearch(final UserSearchCriteria userSearchCriteria, final List preparedStatementValues) {
        final StringBuilder selectQuery = new StringBuilder(SELECT_USER_ROLE_QUERY);

        addWhereClauseUserRoles(selectQuery, preparedStatementValues, userSearchCriteria);
        selectQuery.append(" ORDER BY user_id LIMIT ?");
        preparedStatementValues.add(getMaxUserLimit());
        return selectQuery.toString();

    }

    private int getMaxUserLimit() {
        return userConfiguration.getUserSearchMaxLimit();
    }

    private static final String SELECT_UUIDS_BY_USER_IDS_QUERY = "SELECT id, uuid FROM eg_user WHERE id IN (:ids)";

    /**
     * Returns the SQL query used to fetch user IDs and UUIDs for a batch of numeric user IDs.
     *
     * @return parameterized SQL query string
     */
    public String getUuidsByUserIdsQuery() {
        return SELECT_UUIDS_BY_USER_IDS_QUERY;
    }


    /**
     * Appends dynamic WHERE criteria based on non-null search fields in {@link UserSearchCriteria}.
     *
     * @param selectQuery string builder holding the select query
     * @param preparedStatementValues list to accumulate positional query parameter bindings
     * @param userSearchCriteria user search criteria
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void addWhereClause(final StringBuilder selectQuery, final List preparedStatementValues,
                                final UserSearchCriteria userSearchCriteria) {

        if (CollectionUtils.isEmpty(userSearchCriteria.getId()) && userSearchCriteria.getUserName() == null
                && userSearchCriteria.getName() == null && userSearchCriteria.getEmailId() == null
                && userSearchCriteria.getActive() == null && userSearchCriteria.getTenantId() == null
                && userSearchCriteria.getType() == null && userSearchCriteria.getUuid() == null
                && userSearchCriteria.getMobileNumber() == null && userSearchCriteria.getAadhaarNumber() == null)
            return;

        selectQuery.append(" WHERE");
        boolean isAppendAndClause = false;

        if (userSearchCriteria.getId() != null && !userSearchCriteria.getId().isEmpty()) {
            isAppendAndClause = addAndClauseIfRequired(false, selectQuery);
            selectQuery.append(" userdata.id IN ( ").append(getQueryForCollection(userSearchCriteria.getId(),
                    preparedStatementValues)).append(" )");
        }

        if (userSearchCriteria.getTenantId() != null) {
            isAppendAndClause = addAndClauseIfRequired(isAppendAndClause, selectQuery);
            selectQuery.append(" userdata.tenantid = ?");
            preparedStatementValues.add(userSearchCriteria.getTenantId().trim());
        }

        if (userSearchCriteria.getUserName() != null) {
            isAppendAndClause = addAndClauseIfRequired(isAppendAndClause, selectQuery);
            selectQuery.append(" userdata.username = ?");
            preparedStatementValues.add(userSearchCriteria.getUserName().trim());
        }
        
        if (!isEmpty(userSearchCriteria.getUserNames())) {
            isAppendAndClause = addAndClauseIfRequired(isAppendAndClause, selectQuery);
            selectQuery.append(" userdata.username IN (")
                    .append(getQueryForCollection(userSearchCriteria.getUserNames(), preparedStatementValues))
                    .append(" )");
        }

        if (!userSearchCriteria.isFuzzyLogic() && userSearchCriteria.getName() != null) {
            isAppendAndClause = addAndClauseIfRequired(isAppendAndClause, selectQuery);
            selectQuery.append(" userdata.name = ?");
            preparedStatementValues.add(userSearchCriteria.getName().trim());
        }

        if (userSearchCriteria.getActive() != null) {
            isAppendAndClause = addAndClauseIfRequired(isAppendAndClause, selectQuery);
            selectQuery.append(" userdata.active = ?");
            preparedStatementValues.add(userSearchCriteria.getActive());
        }

        if (userSearchCriteria.getEmailId() != null) {
            isAppendAndClause = addAndClauseIfRequired(isAppendAndClause, selectQuery);
            selectQuery.append(" userdata.emailid = ?");
            preparedStatementValues.add(userSearchCriteria.getEmailId().trim());
        }
//
//        if (userSearchCriteria.getAadhaarNumber() != null) {
//            isAppendAndClause = addAndClauseIfRequired(isAppendAndClause, selectQuery);
//            selectQuery.append(" user.aadhaarnumber = ?");
//            preparedStatementValues.add(userSearchCriteria.getAadhaarNumber().trim());
//        }

        if (userSearchCriteria.getMobileNumber() != null && userSearchCriteria.getAlternatemobilenumber()!=null) {
            isAppendAndClause = addAndClauseIfRequired(isAppendAndClause, selectQuery);
            selectQuery.append(" ( userdata.mobilenumber = ? OR ");
            preparedStatementValues.add(userSearchCriteria.getMobileNumber().trim());
            selectQuery.append(" userdata.alternatemobilenumber = ? )");
            preparedStatementValues.add(userSearchCriteria.getAlternatemobilenumber().trim());
        }
        
        else if(userSearchCriteria.getMobileNumber() != null) {
        	isAppendAndClause = addAndClauseIfRequired(isAppendAndClause, selectQuery);
            selectQuery.append(" userdata.mobilenumber = ? ");
            preparedStatementValues.add(userSearchCriteria.getMobileNumber().trim());
        }

        if (StringUtils.isNotBlank(userSearchCriteria.getAadhaarNumber())) {
            isAppendAndClause = addAndClauseIfRequired(isAppendAndClause, selectQuery);
            selectQuery.append(" userdata.aadhaarnumber = ?");
            preparedStatementValues.add(userSearchCriteria.getAadhaarNumber().trim());
        }

        if (userSearchCriteria.getType() != null) {
            isAppendAndClause = addAndClauseIfRequired(isAppendAndClause, selectQuery);
            selectQuery.append(" userdata.type = ?");
            preparedStatementValues.add(userSearchCriteria.getType().toString());
        }

        if (userSearchCriteria.isFuzzyLogic() && userSearchCriteria.getName() != null) {
            isAppendAndClause = addAndClauseIfRequired(isAppendAndClause, selectQuery);
            selectQuery.append(" userdata.name like ?");
            preparedStatementValues.add("%" + userSearchCriteria.getName().trim() + "%");
        }

        if (!isEmpty(userSearchCriteria.getUuid())) {
            isAppendAndClause = addAndClauseIfRequired(isAppendAndClause, selectQuery);
            selectQuery.append(" userdata.uuid IN (").append(getQueryForCollection(userSearchCriteria.getUuid(),
                    preparedStatementValues)).append(" )");
        }
//        if(!isEmpty(userSearchCriteria.getRoleCodes())){
//            isAppendAndClause = addAndClauseIfRequired(isAppendAndClause, selectQuery);
//            selectQuery.append(" ur.role_code IN (").append(getQueryForCollection(userSearchCriteria.getRoleCodes(),
//                    preparedStatementValues)).append(" )");
//        }
    }

    /**
     * Appends an ORDER BY clause according to the requested sort field or defaults to userdata.name.
     *
     * @param selectQuery        string builder containing the query being constructed
     * @param userSearchCriteria search criteria containing sort parameters
     */
    private void addOrderByClause(final StringBuilder selectQuery, final UserSearchCriteria userSearchCriteria) {
    	 String sortBy = "userdata.name";
         if (userSearchCriteria.getSort() != null && !userSearchCriteria.getSort().isEmpty()) {
             final String[] parts = userSearchCriteria.getSort().get(0).trim().toLowerCase().split("\\s+");
             final boolean validColumn = ALLOWED_SORT_COLUMNS.contains(parts[0]);
             final boolean validDirection = parts.length == 1
                     || (parts.length == 2 && (parts[1].equals("asc") || parts[1].equals("desc")));
             if (validColumn && validDirection)
                 sortBy = "userdata." + parts[0] + (parts.length == 2 ? " " + parts[1] : "");
             else
                 log.warn("Ignoring invalid sort value in user search; defaulting to name");
         }
        selectQuery.append(" ORDER BY ").append(sortBy);
    }

    /**
     * Appends pagination wrapper and binds offset/limit parameters.
     *
     * @param selectQuery string builder holding the select query
     * @param preparedStatementValues list to accumulate positional query parameter bindings
     * @param criteria user search criteria containing offset and limit
     * @return paginated SQL query string
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private String addPagingClause(final StringBuilder selectQuery, final List preparedStatementValues,
                                   final UserSearchCriteria criteria) {

        boolean hasExplicitIds = !CollectionUtils.isEmpty(criteria.getId())
                || !CollectionUtils.isEmpty(criteria.getUuid());
        if (hasExplicitIds && (criteria.getLimit() == null || criteria.getLimit() <= 0)) {
            return selectQuery.toString();
        }

        if (isNull(criteria.getOffset()))
            criteria.setOffset(0);

        int maxLimit = getMaxUserLimit();
        int limit;
        if (criteria.getLimit() != null && criteria.getLimit() > 0) {
            if (criteria.getLimit() > maxLimit) {
                log.warn("Requested user search limit {} exceeds max limit {}, capping at {}",
                        criteria.getLimit(), maxLimit, maxLimit);
                limit = maxLimit;
            } else {
                limit = criteria.getLimit();
            }
        } else {
            log.warn("User search called without limit, capping results at max limit {}", maxLimit);
            limit = maxLimit;
        }

        String finalQuery = PAGINATION_WRAPPER.replace("{baseQuery}", selectQuery);
        preparedStatementValues.add(criteria.getOffset());
        preparedStatementValues.add(criteria.getOffset() + limit);

        return finalQuery;
    }

    /**
     * Appends WHERE clauses specific to user role searches matching role tenant and role codes.
     *
     * @param selectQuery            query string builder
     * @param preparedStatementValues list accumulating prepared statement parameters
     * @param userSearchCriteria     search criteria
     */
    private void addWhereClauseUserRoles(final StringBuilder selectQuery, final List preparedStatementValues,
                                         final UserSearchCriteria userSearchCriteria) {


        selectQuery.append(" WHERE");
        boolean isAppendAndClause = false;

        if (userSearchCriteria.getTenantId() != null) {
            isAppendAndClause = addAndClauseIfRequired(false, selectQuery);
            selectQuery.append(" ur.role_tenantid = ?");
            preparedStatementValues.add(userSearchCriteria.getTenantId().trim());
        }


        if (!isEmpty(userSearchCriteria.getRoleCodes())) {
            isAppendAndClause = addAndClauseIfRequired(isAppendAndClause, selectQuery);
            selectQuery.append(" ur.role_code IN (").append(getQueryForCollection(userSearchCriteria.getRoleCodes(),
                    preparedStatementValues)).append(" )");
        }

    }

    /**
     * Generates a comma-separated parameter placeholder string (e.g. "?, ?, ?") for SQL IN clauses.
     *
     * @param ids              collection of items to bind
     * @param preparedStmtList list accumulating positional prepared statement parameters
     * @return comma-separated placeholder string
     */
    private String getQueryForCollection(List<?> ids, List<Object> preparedStmtList) {
        StringBuilder builder = new StringBuilder();
        Iterator<?> iterator = ids.iterator();
        while (iterator.hasNext()) {
            builder.append(" ?");
            preparedStmtList.add(iterator.next());

            if (iterator.hasNext())
                builder.append(",");
        }
        return builder.toString();
    }

    /**
     * This method is always called at the beginning of the method so that and
     * is prepended before the field's predicate is handled.
     *
     * @param appendAndClauseFlag
     * @param queryString
     * @return boolean indicates if the next predicate should append an "AND"
     */
    private boolean addAndClauseIfRequired(final boolean appendAndClauseFlag, final StringBuilder queryString) {
        if (appendAndClauseFlag)
            queryString.append(" AND");

        return true;
    }

    /**
     * Constructs a SQL query to fetch user details based on the provided search criteria.
     *
     * This method dynamically builds the query by including or excluding address details based on the
     * search criteria - excludeAddress flag, appends the necessary filtering conditions, and applies ordering and pagination.
     *
     * @param userSearchCriteria The criteria used to filter users.
     * @param preparedStatementValues A list to store prepared statement parameters for query execution.
     * @return A fully constructed SQL query string based on the given criteria.
     */
    @SuppressWarnings("rawtypes")
    public String getQueryV2(final UserSearchCriteria userSearchCriteria, final List preparedStatementValues) {
        final StringBuilder selectQuery = new StringBuilder(SELECT_USER_QUERY_V2_NO_ADDRESS);
        addWhereClause(selectQuery, preparedStatementValues, userSearchCriteria);

        addOrderByClause(selectQuery, userSearchCriteria);
        return addPagingClause(selectQuery, preparedStatementValues, userSearchCriteria);
    }
}
