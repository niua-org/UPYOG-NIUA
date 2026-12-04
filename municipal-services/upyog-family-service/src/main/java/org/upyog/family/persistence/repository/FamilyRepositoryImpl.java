package org.upyog.family.persistence.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.upyog.family.domain.model.LineageActionType;
import org.upyog.family.persistence.builder.FamilyQueryBuilder;
import org.upyog.family.persistence.rowmapper.FamilyRowMapper;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.FamilyJsonConverter;
import org.upyog.family.web.contract.AuditDetails;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyAddressDetail;
import org.upyog.family.web.contract.FamilyDocument;
import org.upyog.family.web.contract.FamilyLineage;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilySearchCriteria;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.egov.tracer.model.CustomException;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * JDBC-backed repository implementation persisting family entities to ug_ tables in UPYOG.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Repository
@Slf4j
public class FamilyRepositoryImpl implements FamilyRepository {

    private final JdbcTemplate jdbcTemplate;
    private final FamilyQueryBuilder queryBuilder;
    private final FamilyRowMapper rowMapper;
    private final FamilyJsonConverter jsonConverter;

    /**
     * Constructs a {@link FamilyRepositoryImpl} with required database access and parsing dependencies.
     *
     * @param jdbcTemplate  Spring JDBC template for database reads
     * @param queryBuilder  parameterized SQL query builder for family searches
     * @param rowMapper     result set row mapper assembling {@code Family} aggregates
     * @param jsonConverter JSONB deserialization helper for additional details
     */
    @Autowired
    public FamilyRepositoryImpl(JdbcTemplate jdbcTemplate,
                                FamilyQueryBuilder queryBuilder,
                                FamilyRowMapper rowMapper,
                                FamilyJsonConverter jsonConverter) {
        this.jdbcTemplate = jdbcTemplate;
        this.queryBuilder = queryBuilder;
        this.rowMapper = rowMapper;
        this.jsonConverter = jsonConverter != null ? jsonConverter : new FamilyJsonConverter(new ObjectMapper());
    }

    /**
     * Persists a new Family aggregate, associated members, and verification documents to {@code ug_family},
     * {@code ug_family_member}, and {@code ug_family_document} relational tables.
     *
     * <p>Binds all household attributes including {@code application_status}, {@code application_no},
     * {@code approved_by}, {@code approval_date}, {@code family_certificate_id}, and creates an immutable snapshot
     * in {@code ug_family_audit}.</p>
     *
     * @param family the Family aggregate to persist
     * @return the persisted Family aggregate
     */
    @Override
    @Transactional
    public Family save(Family family) {
        log.info("[UPYOG-FAMILY-REPO] Saving new family: familyId={}, tenant={}", family.getFamilyId(), family.getTenantId());

        if (StringUtils.isBlank(family.getId())) {
            family.setId(UUID.randomUUID().toString());
        }

        String additionalDetailsJson = convertToJsonString(family.getAdditionalDetails());
        String familyType = StringUtils.isNotBlank(family.getFamilyType())
                ? family.getFamilyType()
                : FamilyConstants.TYPE_UPYOG_INTERNAL;

        jdbcTemplate.update(FamilyQueryBuilder.INSERT_FAMILY_SQL,
                family.getId(),
                family.getFamilyId(),
                family.getTenantId(),
                family.getHeadUserUuid(),
                family.getCategory(),
                family.getStatus() != null ? family.getStatus().name() : FamilyConstants.STATUS_ACTIVE,
                familyType,
                additionalDetailsJson,
                family.getAuditDetails() != null ? family.getAuditDetails().getCreatedBy() : null,
                family.getAuditDetails() != null ? family.getAuditDetails().getCreatedTime() : null,
                family.getAuditDetails() != null ? family.getAuditDetails().getLastModifiedBy() : null,
                family.getAuditDetails() != null ? family.getAuditDetails().getLastModifiedTime() : null
        );

        jdbcTemplate.update(FamilyQueryBuilder.INSERT_FAMILY_AUDIT_SQL, family.getFamilyId());

        if (family.getMembers() != null) {
            for (FamilyMember member : family.getMembers()) {
                if (StringUtils.isBlank(member.getId())) {
                    member.setId(UUID.randomUUID().toString());
                }
                member.setFamilyId(family.getFamilyId());
                member.setTenantId(family.getTenantId());

                String memberDetailsJson = convertToJsonString(member.getAdditionalDetails());

                jdbcTemplate.update(FamilyQueryBuilder.INSERT_MEMBER_SQL,
                        member.getId(),
                        member.getMemberId(),
                        member.getFamilyId(),
                        member.getTenantId(),
                        member.getUserUuid(),
                        member.getRelationshipWithHead(),
                        Boolean.TRUE.equals(member.getIsHead()),
                        Boolean.TRUE.equals(member.getIsVerified()),
                        member.getActive() != null ? member.getActive() : Boolean.TRUE,
                        member.getStatus() != null ? member.getStatus().name() : (Boolean.FALSE.equals(member.getActive()) ? FamilyConstants.STATUS_EXITED : FamilyConstants.STATUS_ACTIVE),
                        member.getExitReason() != null ? member.getExitReason().name() : null,
                        member.getExitDate(),
                        member.getConsentToken(),
                        member.getConsentDate(),
                        member.getEffectiveFrom(),
                        member.getEffectiveTo(),
                        memberDetailsJson,
                        member.getAuditDetails() != null ? member.getAuditDetails().getCreatedBy() : null,
                        member.getAuditDetails() != null ? member.getAuditDetails().getCreatedTime() : null,
                        member.getAuditDetails() != null ? member.getAuditDetails().getLastModifiedBy() : null,
                        member.getAuditDetails() != null ? member.getAuditDetails().getLastModifiedTime() : null
                );
            }
        }

        return family;
    }

    /**
     * Updates an existing Family aggregate and synchronizes members and document records in UPYOG.
     *
     * @param family the updated Family aggregate
     * @return the updated Family aggregate
     */
    @Override
    @Transactional
    public Family update(Family family) {
        log.info("[UPYOG-FAMILY-REPO] Updating family: familyId={}, status={}", family.getFamilyId(), family.getStatus());

        String additionalDetailsJson = convertToJsonString(family.getAdditionalDetails());
        String familyType = StringUtils.isNotBlank(family.getFamilyType())
                ? family.getFamilyType()
                : FamilyConstants.TYPE_UPYOG_INTERNAL;

        jdbcTemplate.update(FamilyQueryBuilder.UPDATE_FAMILY_SQL,
                family.getHeadUserUuid(),
                family.getCategory(),
                family.getStatus() != null ? family.getStatus().name() : FamilyConstants.STATUS_ACTIVE,
                familyType,
                additionalDetailsJson,
                family.getAuditDetails() != null ? family.getAuditDetails().getLastModifiedBy() : null,
                family.getAuditDetails() != null ? family.getAuditDetails().getLastModifiedTime() : null,
                family.getFamilyId()
        );

        jdbcTemplate.update(FamilyQueryBuilder.INSERT_FAMILY_AUDIT_SQL, family.getFamilyId());

        if (family.getMembers() != null) {
            for (FamilyMember member : family.getMembers()) {
                String memberDetailsJson = convertToJsonString(member.getAdditionalDetails());

                if (StringUtils.isNotBlank(member.getId()) && existsMember(member.getId())) {
                    jdbcTemplate.update(FamilyQueryBuilder.UPDATE_MEMBER_SQL,
                            member.getMemberId(),
                            member.getUserUuid(),
                            member.getRelationshipWithHead(),
                            Boolean.TRUE.equals(member.getIsHead()),
                            Boolean.TRUE.equals(member.getIsVerified()),
                            member.getActive() != null ? member.getActive() : Boolean.TRUE,
                            member.getStatus() != null ? member.getStatus().name() : (Boolean.FALSE.equals(member.getActive()) ? FamilyConstants.STATUS_EXITED : FamilyConstants.STATUS_ACTIVE),
                            member.getExitReason() != null ? member.getExitReason().name() : null,
                            member.getExitDate(),
                            member.getConsentToken(),
                            member.getConsentDate(),
                            member.getEffectiveFrom(),
                            member.getEffectiveTo(),
                            memberDetailsJson,
                            member.getAuditDetails() != null ? member.getAuditDetails().getLastModifiedBy() : null,
                            member.getAuditDetails() != null ? member.getAuditDetails().getLastModifiedTime() : null,
                            member.getId()
                    );
                } else {
                    if (StringUtils.isBlank(member.getId())) {
                        member.setId(UUID.randomUUID().toString());
                    }
                    member.setFamilyId(family.getFamilyId());
                    member.setTenantId(family.getTenantId());

                    jdbcTemplate.update(FamilyQueryBuilder.INSERT_MEMBER_SQL,
                            member.getId(),
                            member.getMemberId(),
                            member.getFamilyId(),
                            member.getTenantId(),
                            member.getUserUuid(),
                            member.getRelationshipWithHead(),
                            Boolean.TRUE.equals(member.getIsHead()),
                            Boolean.TRUE.equals(member.getIsVerified()),
                            member.getActive() != null ? member.getActive() : Boolean.TRUE,
                            member.getStatus() != null ? member.getStatus().name() : (Boolean.FALSE.equals(member.getActive()) ? FamilyConstants.STATUS_EXITED : FamilyConstants.STATUS_ACTIVE),
                            member.getExitReason() != null ? member.getExitReason().name() : null,
                            member.getExitDate(),
                            member.getConsentToken(),
                            member.getConsentDate(),
                            member.getEffectiveFrom(),
                            member.getEffectiveTo(),
                            memberDetailsJson,
                            member.getAuditDetails() != null ? member.getAuditDetails().getCreatedBy() : null,
                            member.getAuditDetails() != null ? member.getAuditDetails().getCreatedTime() : null,
                            member.getAuditDetails() != null ? member.getAuditDetails().getLastModifiedBy() : null,
                            member.getAuditDetails() != null ? member.getAuditDetails().getLastModifiedTime() : null
                    );
                }
            }
        }

        return family;
    }

    /**
     * Executes dynamic SQL query search for family units in UPYOG using JdbcTemplate and FamilyRowMapper.
     *
     * @param criteria query search filters
     * @return list of matching Family domain objects
     */
    @Override
    public List<Family> search(FamilySearchCriteria criteria) {
        List<Object> preparedStmtList = new ArrayList<>();
        String sql = queryBuilder.getFamilySearchQuery(criteria, preparedStmtList);
        log.debug("[UPYOG-FAMILY-REPO] Executing search SQL: {} with params: {}", sql, preparedStmtList);
        List<Family> families = jdbcTemplate.query(sql, preparedStmtList.toArray(), rowMapper);
        hydrateAddressesAndDocuments(families);
        return families;
    }

    /**
     * Finds a unique Family aggregate by its family identifier and tenant identifier.
     *
     * @param familyId unique family identifier
     * @param tenantId tenant identifier representing city/state hierarchy
     * @return Optional containing the Family aggregate if found, otherwise Optional.empty()
     */
    @Override
    public Optional<Family> findByFamilyIdAndTenantId(String familyId, String tenantId) {
        if (StringUtils.isBlank(familyId) || StringUtils.isBlank(tenantId)) {
            return Optional.empty();
        }
        FamilySearchCriteria criteria = FamilySearchCriteria.builder()
                .familyId(familyId)
                .tenantId(tenantId)
                .limit(1)
                .offset(0)
                .build();
        List<Family> families = search(criteria);
        return (families != null && !families.isEmpty()) ? Optional.of(families.get(0)) : Optional.empty();
    }

    /**
     * Queries active family IDs for a citizen UUID to enforce multi-family exclusivity in UPYOG.
     *
     * @param userUuid citizen user UUID
     * @return list of active family ID strings
     */
    @Override
    public List<String> findActiveFamilyIdsByMemberUuid(String userUuid) {
        List<Object> preparedStmtList = new ArrayList<>();
        String sql = queryBuilder.getActiveFamilyByMemberUuidQuery(userUuid, preparedStmtList);
        return jdbcTemplate.queryForList(sql, preparedStmtList.toArray(), String.class);
    }

    /**
     * Inserts a historical genealogy event into ug_family_lineage in UPYOG.
     *
     * @param lineage the lineage event record
     */
    @Override
    @Transactional
    public void saveLineage(FamilyLineage lineage) {
        log.info("[UPYOG-FAMILY-REPO] Persisting family lineage: parent={}, child={}, action={}",
                lineage.getParentFamilyId(), lineage.getChildFamilyId(), lineage.getActionType());

        if (StringUtils.isBlank(lineage.getId())) {
            lineage.setId(UUID.randomUUID().toString());
        }

        jdbcTemplate.update(FamilyQueryBuilder.INSERT_LINEAGE_SQL,
                lineage.getId(),
                lineage.getParentFamilyId(),
                lineage.getChildFamilyId(),
                lineage.getActionType() != null ? lineage.getActionType().name() : null,
                lineage.getReason(),
                lineage.getCreatedTime() != null ? lineage.getCreatedTime() : System.currentTimeMillis()
        );
    }

    /**
     * Retrieves lineage history for a family unit from ug_family_lineage in UPYOG.
     *
     * @param familyId unique family identifier
     * @return list of FamilyLineage events
     */
    @Override
    public List<FamilyLineage> findLineageByFamilyId(String familyId) {
        String sql = FamilyQueryBuilder.SELECT_LINEAGE_BY_FAMILY_ID_SQL;
        return jdbcTemplate.query(sql, (rs, rowNum) -> FamilyLineage.builder()
                .id(rs.getString("id"))
                .parentFamilyId(rs.getString("parent_family_id"))
                .childFamilyId(rs.getString("child_family_id"))
                .actionType(LineageActionType.fromValue(rs.getString("action_type")))
                .reason(rs.getString("reason"))
                .createdTime(rs.getLong("created_time"))
                .build(), familyId, familyId);
    }

    /**
     * Checks if a member record exists in the ug_family_member database table.
     *
     * @param memberId unique member record identifier
     * @return true if the member row exists, false otherwise
     */
    private boolean existsMember(String memberId) {
        Integer count = jdbcTemplate.queryForObject(FamilyQueryBuilder.EXISTS_MEMBER_SQL, Integer.class, memberId);
        return count != null && count > 0;
    }

    /**
     * Helper method to serialize an object into a JSON string using the injected jsonConverter.
     *
     * @param obj object to serialize
     * @return JSON string or null if object is null or serialization fails
     */
    private String convertToJsonString(Object obj) {
        return jsonConverter.convertToJsonString(obj);
    }

    private String resolveMemberOwnerId(FamilyMember member) {
        if (member == null) {
            return null;
        }
        return StringUtils.isNotBlank(member.getMemberId()) ? member.getMemberId() : member.getId();
    }

    /**
     * Batch-hydrates household address details and owner-scoped documents into resolved families and members.
     *
     * @param families resolved family aggregates from base search
     * @throws CustomException if database queries fail during batch hydration
     */
    private void hydrateAddressesAndDocuments(List<Family> families) {
        if (families == null || families.isEmpty()) {
            return;
        }
        List<String> familyIds = families.stream()
                .map(Family::getFamilyId)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .collect(Collectors.toList());
        if (familyIds.isEmpty()) {
            return;
        }

        // 1. Batch hydrate household addressDetails by familyId
        String addrSql = queryBuilder.buildBatchInQuery(
                FamilyQueryBuilder.SELECT_ADDRESS_BY_FAMILY_IDS_PREFIX, familyIds.size(), "ORDER BY created_time ASC");
        try {
            List<FamilyAddressDetail> addrRows = jdbcTemplate.query(addrSql, familyIds.toArray(), (rs, rowNum) -> mapAddressRow(rs));
            if (addrRows != null && !addrRows.isEmpty()) {
                Map<String, List<FamilyAddressDetail>> byFamily = addrRows.stream()
                        .filter(a -> StringUtils.isNotBlank(a.getFamilyId()))
                        .collect(Collectors.groupingBy(FamilyAddressDetail::getFamilyId));
                for (Family f : families) {
                    List<FamilyAddressDetail> list = byFamily.get(f.getFamilyId());
                    if (list != null) {
                        f.setAddressDetails(list);
                    }
                }
            }
        } catch (DataAccessException ex) {
            log.error("[UPYOG-FAMILY-REPO] Batch address hydration failed", ex);
            throw new CustomException(FamilyConstants.ERROR_DB_FETCH_FAILED,
                    "Failed to fetch family address details: " + ex.getMessage());
        }

        // 2. Single batch hydrate ug_family_document for both families (familyId) and members (memberId)
        Set<String> ownerIds = new LinkedHashSet<>(familyIds);
        for (Family f : families) {
            if (f.getMembers() != null) {
                f.getMembers().stream()
                        .map(this::resolveMemberOwnerId)
                        .filter(StringUtils::isNotBlank)
                        .forEach(ownerIds::add);
            }
        }
        String docSql = queryBuilder.buildBatchInQuery(
                FamilyQueryBuilder.SELECT_DOCS_BY_OWNER_IDS_PREFIX, ownerIds.size(), "ORDER BY created_time ASC");
        try {
            List<FamilyDocument> docRows = jdbcTemplate.query(docSql, ownerIds.toArray(), (rs, rowNum) -> mapDocumentRow(rs));
            if (docRows == null || docRows.isEmpty()) {
                return;
            }
            Map<String, List<FamilyDocument>> familyDocsMap = new HashMap<>();
            Map<String, List<FamilyDocument>> memberDocsMap = new HashMap<>();
            for (FamilyDocument d : docRows) {
                if (FamilyConstants.DOC_OWNER_FAMILY.equalsIgnoreCase(d.getOwnerType())) {
                    familyDocsMap.computeIfAbsent(d.getOwnerId(), k -> new ArrayList<>()).add(d);
                } else if (StringUtils.isNotBlank(d.getOwnerId())) {
                    memberDocsMap.computeIfAbsent(d.getOwnerId(), k -> new ArrayList<>()).add(d);
                }
            }
            for (Family f : families) {
                List<FamilyDocument> fDocs = familyDocsMap.get(f.getFamilyId());
                if (fDocs != null) {
                    f.setDocuments(fDocs);
                }
                if (f.getMembers() != null) {
                    for (FamilyMember m : f.getMembers()) {
                        List<FamilyDocument> mDocs = memberDocsMap.get(resolveMemberOwnerId(m));
                        if (mDocs != null) {
                            m.setDocuments(mDocs);
                            for (FamilyDocument md : mDocs) {
                                if (FamilyConstants.DOC_OWNER_VOTER_ID.equalsIgnoreCase(md.getOwnerType())
                                        && StringUtils.isBlank(m.getVoterIdDocFilestoreId())) {
                                    m.setVoterIdDocFilestoreId(md.getFilestoreId());
                                } else if (FamilyConstants.DOC_OWNER_DIVYANG_CERT.equalsIgnoreCase(md.getOwnerType())
                                        && StringUtils.isBlank(m.getDivyangDocFilestoreId())) {
                                    m.setDivyangDocFilestoreId(md.getFilestoreId());
                                }
                            }
                        }
                    }
                }
            }
        } catch (DataAccessException ex) {
            log.error("[UPYOG-FAMILY-REPO] Batch document hydration failed", ex);
            throw new CustomException(FamilyConstants.ERROR_DB_FETCH_FAILED,
                    "Failed to fetch family document records: " + ex.getMessage());
        }
    }

    private FamilyAddressDetail mapAddressRow(ResultSet rs) throws SQLException {
        return FamilyAddressDetail.builder()
                .id(rs.getString("id"))
                .familyId(rs.getString("family_id"))
                .addressType(rs.getString("address_type"))
                .houseNo(rs.getString("house_no"))
                .addressLine1(rs.getString("address_line_1"))
                .addressLine2(rs.getString("address_line_2"))
                .streetName(rs.getString("street_name"))
                .landmark(rs.getString("landmark"))
                .city(rs.getString("city"))
                .cityCode(rs.getString("city_code"))
                .locality(rs.getString("locality"))
                .localityCode(rs.getString("locality_code"))
                .pincode(rs.getString("pincode"))
                .ownsResidenceProperty(rs.getObject("owns_residence_property") != null ? rs.getBoolean("owns_residence_property") : null)
                .electricityConsumerNo(rs.getString("electricity_consumer_no"))
                .electricityProvider(rs.getString("electricity_provider"))
                .propertyOwnership(rs.getString("property_ownership"))
                .electricityConsumerSource(rs.getString("electricity_consumer_source"))
                .electricityBillFilestoreId(rs.getString("electricity_bill_filestore_id"))
                .addressProofFilestoreId(rs.getString("address_proof_filestore_id"))
                .additionalDetails(jsonConverter.parseJson(rs.getString("additional_details")))
                .auditDetails(readRowAudit(rs))
                .build();
    }

    private FamilyDocument mapDocumentRow(ResultSet rs) throws SQLException {
        return FamilyDocument.builder()
                .id(rs.getString("id"))
                .ownerId(rs.getString("owner_id"))
                .ownerType(rs.getString("owner_type"))
                .tenantId(rs.getString("tenant_id"))
                .documentType(rs.getString("document_type"))
                .filestoreId(rs.getString("filestore_id"))
                .active(rs.getObject("active") != null ? rs.getBoolean("active") : null)
                .additionalDetails(jsonConverter.parseJson(rs.getString("additional_details")))
                .auditDetails(readRowAudit(rs))
                .build();
    }

    private AuditDetails readRowAudit(ResultSet rs) throws SQLException {
        return AuditDetails.builder()
                .createdBy(rs.getString("created_by"))
                .createdTime(rs.getObject("created_time") != null ? rs.getLong("created_time") : null)
                .lastModifiedBy(rs.getString("last_modified_by"))
                .lastModifiedTime(rs.getObject("last_modified_time") != null ? rs.getLong("last_modified_time") : null)
                .build();
    }
}
