package org.egov.user.persistence.repository;

import static org.springframework.util.StringUtils.isEmpty;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.enums.BloodGroup;
import org.egov.user.domain.model.enums.Gender;
import org.egov.user.domain.model.enums.GuardianRelation;
import org.egov.user.domain.model.enums.UserType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.egov.user.repository.builder.AuditQueryBuilder;
import org.springframework.stereotype.Repository;

/**
 * Repository layer for recording audit snapshots of user profiles into the {@code eg_user_audit_table}.
 */
@Repository
public class AuditRepository {

    private static final String COL_BLOODGROUP = "bloodgroup";
    private static final String COL_GENDER = "gender";
    private static final String COL_GUARDIAN_RELATION = "guardianrelation";

	public static final String INSERT_AUDIT_DETAILS = AuditQueryBuilder.INSERT_AUDIT_DETAILS;

	private NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    private JdbcTemplate jdbcTemplate;

    /**
     * Constructs a new {@link AuditRepository} with JDBC templates.
     *
     * @param namedParameterJdbcTemplate named parameter JDBC template for parameterized queries
     * @param jdbcTemplate               standard Spring JDBC template
     */
    public AuditRepository(NamedParameterJdbcTemplate namedParameterJdbcTemplate, JdbcTemplate jdbcTemplate) {
        this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
        this.jdbcTemplate = jdbcTemplate;
    }    

    /**
     * Persists an audit snapshot record of the user prior to an update.
     *
     * @param oldUser snapshot of user before changes
     * @param userId  numeric ID of requester
     * @param uuid    UUID of requester
     */
	public void auditUser(User oldUser, long userId, String uuid) {
			
		Map<String, Object> auditInputs = new HashMap<>();

    	
    	auditInputs.put("auditcreatedby", uuid);
    	auditInputs.put("auditcreatedtime", System.currentTimeMillis() );
    	
    	auditInputs.put("id", oldUser.getId());
        auditInputs.put("uuid", oldUser.getUuid());
    	
    	auditInputs.put("username", oldUser.getUsername());
        auditInputs.put("type", oldUser.getType().toString());
        auditInputs.put("tenantid", oldUser.getTenantId());
        auditInputs.put("aadhaarnumber", oldUser.getAadhaarNumber());

        auditInputs.put("accountlocked", oldUser.getAccountLocked());
        auditInputs.put("accountlockeddate", oldUser.getAccountLockedDate());
        

        auditInputs.put("active", oldUser.getActive());
        auditInputs.put("altcontactnumber", oldUser.getAltContactNumber());

        List<Enum> bloodGroupEnumValues = Arrays.asList(BloodGroup.values());
        if (oldUser.getBloodGroup() != null) {
            if (bloodGroupEnumValues.contains(oldUser.getBloodGroup()))
                auditInputs.put(COL_BLOODGROUP, oldUser.getBloodGroup().toString());
            else
                auditInputs.put(COL_BLOODGROUP, "");
        }
        else {
            auditInputs.put(COL_BLOODGROUP, "");
        }

        
        auditInputs.put("dob", oldUser.getDob());
        
        auditInputs.put("emailid", oldUser.getEmailId());

        if (oldUser.getGender() != null) {
            if (Gender.FEMALE.toString().equals(oldUser.getGender().toString())) {
                auditInputs.put(COL_GENDER, 1);
            } else if (Gender.MALE.toString().equals(oldUser.getGender().toString())) {
                auditInputs.put(COL_GENDER, 2);
            } else if (Gender.OTHERS.toString().equals(oldUser.getGender().toString())) {
                auditInputs.put(COL_GENDER, 3);
            } else if (Gender.TRANSGENDER.toString().equals(oldUser.getGender().toString())) {
                auditInputs.put(COL_GENDER, 4); 
            } else {
                auditInputs.put(COL_GENDER, 0);
            }
        } else {
            auditInputs.put(COL_GENDER, 0);
        }
        auditInputs.put("guardian", oldUser.getGuardian());

        List<Enum> enumValues = Arrays.asList(GuardianRelation.values());
        if (oldUser.getGuardianRelation() != null) {
            if(enumValues.contains(oldUser.getGuardianRelation()))
                auditInputs.put(COL_GUARDIAN_RELATION, oldUser.getGuardianRelation().toString());
            else {
                auditInputs.put(COL_GUARDIAN_RELATION, "");
            }
            
        } else {
            auditInputs.put(COL_GUARDIAN_RELATION, "");
        }
        auditInputs.put("identificationmark", oldUser.getIdentificationMark());
        auditInputs.put("locale", oldUser.getLocale());
        auditInputs.put("mobilenumber", oldUser.getMobileNumber());

        auditInputs.put("name", oldUser.getName());
        auditInputs.put("pan", oldUser.getPan());

        if (!isEmpty(oldUser.getPassword()))
            auditInputs.put("password", oldUser.getPassword());
        else {
        	auditInputs.put("password", "");
        }
        

        if ( oldUser.getPhoto() != null && oldUser.getPhoto().contains("http")) {
            auditInputs.put("photo", oldUser.getPhoto());
        }
        else {
        	auditInputs.put("photo", "");
        }

        
        auditInputs.put("pwdexpirydate", oldUser.getPasswordExpiryDate());
        
        auditInputs.put("salutation", oldUser.getSalutation());
        auditInputs.put("signature", oldUser.getSignature());
        auditInputs.put("title", oldUser.getTitle());


        List<Enum> userTypeEnumValues = Arrays.asList(UserType.values());
        if (oldUser.getType() != null) {
            if (userTypeEnumValues.contains(oldUser.getType()))
                auditInputs.put("type", oldUser.getType().toString());
            else {
                auditInputs.put("type", "");
            }
        }
        else {
            auditInputs.put("type", "");
        }
        

        auditInputs.put("alternatemobilenumber", oldUser.getAlternateMobileNumber());

        auditInputs.put("father_name", oldUser.getFatherName());
        auditInputs.put("mother_name", oldUser.getMotherName());
        auditInputs.put("spouse_name", oldUser.getSpouseName());
        auditInputs.put("caste", oldUser.getCaste());
        auditInputs.put("is_specially_abled", Boolean.TRUE.equals(oldUser.getIsSpeciallyAbled()));
        auditInputs.put("is_identity_verified", Boolean.TRUE.equals(oldUser.getIsIdentityVerified()));
        auditInputs.put("identity_verified_date", oldUser.getIdentityVerifiedDate());
        auditInputs.put("identity_verified_source", oldUser.getIdentityVerifiedSource());
        auditInputs.put("last_resync_date", oldUser.getLastResyncDate());
        auditInputs.put("editted_count", oldUser.getEdittedCount() != null ? oldUser.getEdittedCount() : 0);
        auditInputs.put("last_login_method", oldUser.getLastLoginMethod());

        namedParameterJdbcTemplate.update(INSERT_AUDIT_DETAILS, auditInputs); 
    	
	}

}
