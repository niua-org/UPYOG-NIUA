package org.upyog.tp.service.impl;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.lang.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.constant.TreePruningConstants;
import org.upyog.tp.repository.TreePruningRepository;
import org.upyog.tp.service.DemandService;
import org.upyog.tp.service.EnrichmentService;
import org.upyog.tp.service.TpEncryptionService;
import org.upyog.tp.service.TreePruningService;
import org.upyog.tp.service.UserIdentityResolutionService;
import org.upyog.tp.service.UserService;
import org.upyog.tp.service.WorkflowService;
import org.upyog.tp.web.models.Address;
import org.upyog.tp.web.models.ApplicantDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingRequest;
import org.upyog.tp.web.models.treePruning.TreePruningBookingSearchCriteria;
import org.upyog.tp.web.models.workflow.State;

import digit.models.coremodels.PaymentRequest;
import lombok.extern.slf4j.Slf4j;

/**
 * Core implementation of {@link TreePruningService} handling booking creation, scoped search,
 * detail search with batch decryption, and status updates.
 */
@Service
@Slf4j
public class TreePruningServiceImpl implements TreePruningService {

    private static final ObjectMapper ADDITIONAL_DETAILS_MAPPER = new ObjectMapper();

    private final EnrichmentService enrichmentService;
    private final TreePruningRepository treePruningRepository;
    private final WorkflowService workflowService;
    private final DemandService demandService;
    private final UserService userService;
    private final TreePruningConfiguration config;
    private final UserIdentityResolutionService userIdentityResolutionService;
    private final TpEncryptionService tpEncryptionService;

    /**
     * Constructs a {@link TreePruningServiceImpl} with required dependencies.
     *
     * @param enrichmentService             the enrichment service
     * @param treePruningRepository         the booking repository
     * @param workflowService               the workflow service
     * @param demandService                 the demand service
     * @param userService                   the user service
     * @param config                        the tree pruning configuration
     * @param userIdentityResolutionService the user identity resolution service
     * @param tpEncryptionService           the encryption service
     */
    public TreePruningServiceImpl(EnrichmentService enrichmentService, TreePruningRepository treePruningRepository,
                                  WorkflowService workflowService, DemandService demandService, UserService userService,
                                  TreePruningConfiguration config,
                                  UserIdentityResolutionService userIdentityResolutionService,
                                  TpEncryptionService tpEncryptionService) {
        this.enrichmentService = enrichmentService;
        this.treePruningRepository = treePruningRepository;
        this.workflowService = workflowService;
        this.demandService = demandService;
        this.userService = userService;
        this.config = config;
        this.userIdentityResolutionService = userIdentityResolutionService;
        this.tpEncryptionService = tpEncryptionService;
    }

    /**
     * Authorizes/resolves the applicant and address, enriches metadata, transitions workflow,
     * and publishes a sanitized booking creation event to Kafka.
     *
     * @param treePruningRequest the incoming booking creation request
     * @return the created {@link TreePruningBookingDetail}
     */
    @Override
    public TreePruningBookingDetail createNewTreePruningBookingRequest(TreePruningBookingRequest treePruningRequest) {
        String callerUuid = treePruningRequest.getRequestInfo() != null
                && treePruningRequest.getRequestInfo().getUserInfo() != null
                ? treePruningRequest.getRequestInfo().getUserInfo().getUuid()
                : null;
        log.info("Create Tree Pruning booking for user : {}", callerUuid);

        TreePruningBookingDetail detail = treePruningRequest.getTreePruningBookingDetail();
        userIdentityResolutionService.resolveAndAuthorize(treePruningRequest.getRequestInfo(), detail);

        enrichmentService.enrichCreateTreePruningRequest(treePruningRequest);

        workflowService.updateWorkflowStatus(null, treePruningRequest);
        if (StringUtils.isBlank(detail.getLocalityCode()) && StringUtils.isNotBlank(detail.getAddressDetailId())) {
            try {
                Address resolvedAddr = userIdentityResolutionService.fetchAddressById(
                        treePruningRequest.getRequestInfo(), detail.getApplicantUuid(),
                        Long.valueOf(detail.getAddressDetailId()), detail.getTenantId());
                if (resolvedAddr != null && StringUtils.isNotBlank(resolvedAddr.getLocality())) {
                    detail.setLocalityCode(resolvedAddr.getLocality());
                }
            } catch (NumberFormatException ignored) {
                // Non-numeric legacy addressDetailId; skip locality enrichment
            }
        }

        encryptApplicantFieldsIntoAdditionalDetails(detail);

        treePruningRepository.saveTreePruningBooking(buildSanitizedKafkaRequest(treePruningRequest));

        stripEncryptedFieldsFromAdditionalDetails(detail);

        return detail;
    }

    /**
     * Searches Tree Pruning bookings with caller scoping and batched user/address summary enrichment.
     *
     * @param requestInfo the request info
     * @param criteria    the search criteria
     * @return list of summary {@link TreePruningBookingDetail} records
     */
    @Override
    public List<TreePruningBookingDetail> getTreePruningBookingDetails(RequestInfo requestInfo,
                                                                       TreePruningBookingSearchCriteria criteria) {
        TreePruningBookingSearchCriteria scoped = scopeSearchCriteria(requestInfo, criteria, false);
        List<TreePruningBookingDetail> applications = treePruningRepository
                .getTreePruningBookingDetails(scoped);

        if (CollectionUtils.isEmpty(applications)) {
            return new ArrayList<>();
        }
        enrichBookingsBatch(requestInfo, applications);
        return applications.stream()
                .map(this::toSearchSummary)
                .collect(Collectors.toList());
    }

    private TreePruningBookingDetail toSearchSummary(TreePruningBookingDetail booking) {
        ApplicantDetail summaryApplicant = booking.getApplicantDetail() != null
                ? ApplicantDetail.builder()
                        .name(booking.getApplicantDetail().getName())
                        .mobileNumber(booking.getApplicantDetail().getMobileNumber())
                        .build()
                : null;
        Address summaryAddress = booking.getAddress() != null
                ? Address.builder()
                        .locality(booking.getAddress().getLocality())
                        .localityCode(booking.getAddress().getLocalityCode())
                        .build()
                : null;
        return TreePruningBookingDetail.builder()
                .bookingNo(booking.getBookingNo())
                .bookingStatus(booking.getBookingStatus())
                .mobileNumber(booking.getMobileNumber())
                .localityCode(booking.getLocalityCode())
                .applicantDetail(summaryApplicant)
                .address(summaryAddress)
                .build();
    }

    /**
     * Searches tree pruning booking details with full address enrichment and batch decryption.
     *
     * @param requestInfo the request info
     * @param criteria    the search criteria
     * @return list of enriched booking details
     */
    @Override
    public List<TreePruningBookingDetail> getTreePruningBookingDetailSearch(RequestInfo requestInfo,
                                                                            TreePruningBookingSearchCriteria criteria) {
        TreePruningBookingSearchCriteria scoped = scopeSearchCriteria(requestInfo, criteria, false);
        List<TreePruningBookingDetail> applications = treePruningRepository
                .getTreePruningBookingDetails(scoped);

        if (CollectionUtils.isEmpty(applications)) {
            return new ArrayList<>();
        }
        enrichBookingsBatch(requestInfo, applications);
        List<String> ciphertexts = new ArrayList<>();
        List<Consumer<String>> setters = new ArrayList<>();
        for (TreePruningBookingDetail booking : applications) {
            collectEncryptedAdditionalDetails(booking, ciphertexts, setters);
        }
        if (!ciphertexts.isEmpty()) {
            List<String> decrypted = tpEncryptionService.decryptBatch(ciphertexts);
            for (int i = 0; i < setters.size() && i < decrypted.size(); i++) {
                String plain = decrypted.get(i);
                if (plain != null) {
                    setters.get(i).accept(plain);
                }
            }
        }
        return applications;
    }

    private void enrichBookingsBatch(RequestInfo requestInfo, List<TreePruningBookingDetail> applications) {
        List<String> applicantUuids = applications.stream()
                .map(TreePruningBookingDetail::getApplicantUuid)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .collect(Collectors.toList());
        Map<String, org.upyog.tp.web.models.user.User> usersMap =
                userIdentityResolutionService.fetchUsersMap(requestInfo, applicantUuids);
        Map<Long, org.upyog.tp.web.models.user.AddressV2> addressV2Map =
                userIdentityResolutionService.fetchAddressV2Map(requestInfo, applications);

        for (TreePruningBookingDetail booking : applications) {
            org.upyog.tp.web.models.user.User user = usersMap.get(booking.getApplicantUuid());
            if (user != null) {
                ApplicantDetail applicantDetail = booking.getApplicantDetail() != null
                        ? booking.getApplicantDetail()
                        : new ApplicantDetail();
                applicantDetail.setName(user.getName());
                applicantDetail.setMobileNumber(user.getMobileNumber());
                applicantDetail.setBookingId(booking.getBookingId());
                booking.setApplicantDetail(applicantDetail);
                if (StringUtils.isBlank(booking.getMobileNumber()) && StringUtils.isNotBlank(user.getMobileNumber())) {
                    booking.setMobileNumber(user.getMobileNumber());
                }
            }
            if (StringUtils.isNotBlank(booking.getAddressDetailId())) {
                try {
                    Long addrId = Long.valueOf(booking.getAddressDetailId());
                    org.upyog.tp.web.models.user.AddressV2 addrV2 = addressV2Map.get(addrId);
                    if (addrV2 != null) {
                        Address matchedAddress = userIdentityResolutionService.toAddress(addrV2);
                        if (matchedAddress != null) {
                            booking.setAddress(matchedAddress);
                            if (StringUtils.isBlank(booking.getLocalityCode())
                                    && StringUtils.isNotBlank(matchedAddress.getLocalityCode())) {
                                booking.setLocalityCode(matchedAddress.getLocalityCode());
                            }
                        }
                        if (booking.getLatitude() == null && addrV2.getLatitude() != null) {
                            booking.setLatitude(BigDecimal.valueOf(addrV2.getLatitude()));
                        }
                        if (booking.getLongitude() == null && addrV2.getLongitude() != null) {
                            booking.setLongitude(BigDecimal.valueOf(addrV2.getLongitude()));
                        }
                    }
                } catch (NumberFormatException ignored) {
                    // Non-numeric legacy addressDetailId; skip address lookup
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void encryptApplicantFieldsIntoAdditionalDetails(TreePruningBookingDetail detail) {
        Map<String, Object> sanitized = new LinkedHashMap<>();
        ApplicantDetail applicant = detail.getApplicantDetail();
        if (applicant != null) {
            if (StringUtils.isNotBlank(applicant.getEmailId())) {
                sanitized.put(TreePruningConstants.ENCRYPTED_EMAIL_ID,
                        tpEncryptionService.encrypt(applicant.getEmailId()));
            }
            if (StringUtils.isNotBlank(applicant.getAlternateNumber())) {
                sanitized.put(TreePruningConstants.ENCRYPTED_ALTERNATE_NUMBER,
                        tpEncryptionService.encrypt(applicant.getAlternateNumber()));
            }
        }
        detail.setAdditionalDetails(sanitized.isEmpty() ? null : sanitized);
    }

    private TreePruningBookingRequest buildSanitizedKafkaRequest(TreePruningBookingRequest source) {
        TreePruningBookingDetail detail = source.getTreePruningBookingDetail();
        TreePruningBookingDetail sanitizedDetail = TreePruningBookingDetail.builder()
                .bookingId(detail.getBookingId())
                .bookingNo(detail.getBookingNo())
                .applicantUuid(detail.getApplicantUuid())
                .reasonForPruning(detail.getReasonForPruning())
                .latitude(detail.getLatitude())
                .longitude(detail.getLongitude())
                .paymentDate(detail.getPaymentDate())
                .applicationDate(detail.getApplicationDate())
                .bookingCreatedBy(detail.getBookingCreatedBy())
                .tenantId(detail.getTenantId())
                .addressDetailId(detail.getAddressDetailId())
                .bookingStatus(detail.getBookingStatus())
                .receiptNo(detail.getReceiptNo())
                .paymentReceiptFilestoreId(detail.getPaymentReceiptFilestoreId())
                .localityCode(detail.getLocalityCode())
                .workflow(detail.getWorkflow())
                .documentDetails(detail.getDocumentDetails())
                .additionalDetails(detail.getAdditionalDetails())
                .auditDetails(detail.getAuditDetails())
                .build();
        return TreePruningBookingRequest.builder()
                .requestInfo(source.getRequestInfo())
                .treePruningBookingDetail(sanitizedDetail)
                .build();
    }

    @SuppressWarnings("unchecked")
    private void stripEncryptedFieldsFromAdditionalDetails(TreePruningBookingDetail detail) {
        if (detail.getAdditionalDetails() instanceof Map<?, ?> rawMap) {
            Map<String, Object> cleaned = new LinkedHashMap<>((Map<String, Object>) rawMap);
            cleaned.remove(TreePruningConstants.ENCRYPTED_EMAIL_ID);
            cleaned.remove(TreePruningConstants.ENCRYPTED_ALTERNATE_NUMBER);
            detail.setAdditionalDetails(cleaned.isEmpty() ? null : cleaned);
        }
    }

    @SuppressWarnings("unchecked")
    private void collectEncryptedAdditionalDetails(TreePruningBookingDetail booking,
                                                   List<String> ciphertexts,
                                                   List<Consumer<String>> setters) {
        Map<String, Object> additionalMap;
        if (booking.getAdditionalDetails() instanceof Map<?, ?> rawMap) {
            additionalMap = new LinkedHashMap<>((Map<String, Object>) rawMap);
        } else if (booking.getAdditionalDetails() instanceof JsonNode jsonNode && jsonNode.isObject()) {
            additionalMap = ADDITIONAL_DETAILS_MAPPER.convertValue(
                    jsonNode, new TypeReference<LinkedHashMap<String, Object>>() {
                    });
        } else {
            return;
        }
        if (booking.getApplicantDetail() == null) {
            booking.setApplicantDetail(new ApplicantDetail());
        }
        Object encEmail = additionalMap.remove(TreePruningConstants.ENCRYPTED_EMAIL_ID);
        if (encEmail != null && StringUtils.isNotBlank(String.valueOf(encEmail))) {
            ciphertexts.add(String.valueOf(encEmail));
            setters.add(val -> booking.getApplicantDetail().setEmailId(val));
        }
        Object encAlt = additionalMap.remove(TreePruningConstants.ENCRYPTED_ALTERNATE_NUMBER);
        if (encAlt != null && StringUtils.isNotBlank(String.valueOf(encAlt))) {
            ciphertexts.add(String.valueOf(encAlt));
            setters.add(val -> booking.getApplicantDetail().setAlternateNumber(val));
        }
        booking.setAdditionalDetails(additionalMap.isEmpty() ? null : additionalMap);
    }

    private TreePruningBookingSearchCriteria scopeSearchCriteria(RequestInfo requestInfo,
                                                                 TreePruningBookingSearchCriteria source,
                                                                 boolean countCall) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            throw new CustomException(TreePruningConstants.UNAUTHORIZED, "User information is missing in RequestInfo");
        }
        if (source == null) {
            throw new CustomException(TreePruningConstants.INVALID_SEARCH_CRITERIA, "Search criteria is required");
        }

        TreePruningBookingSearchCriteria scoped = TreePruningBookingSearchCriteria.builder()
                .tenantId(source.getTenantId())
                .status(source.getStatus())
                .bookingNo(source.getBookingNo())
                .mobileNumber(source.getMobileNumber())
                .localityCode(source.getLocalityCode())
                .offset(source.getOffset())
                .limit(source.getLimit())
                .fromDate(source.getFromDate())
                .toDate(source.getToDate())
                .isCountCall(countCall)
                .createdBy(null)
                .userUuids(null)
                .build();

        org.egov.common.contract.request.User caller = requestInfo.getUserInfo();
        String userType = caller.getType();
        if (TreePruningConstants.CITIZEN.equalsIgnoreCase(userType)) {
            if (StringUtils.isBlank(caller.getUuid())) {
                throw new CustomException(TreePruningConstants.INVALID_USER_UUID, "Citizen user UUID is missing");
            }
            if (StringUtils.isNotBlank(scoped.getMobileNumber())) {
                throw new CustomException(TreePruningConstants.UNAUTHORIZED_SEARCH,
                        "Citizen cannot search by mobile number");
            }
            scoped.setUserUuids(Collections.singletonList(caller.getUuid()));
            return scoped;
        }

        if (TreePruningConstants.EMPLOYEE.equalsIgnoreCase(userType) && hasEmployeeRole(caller)) {
            if (StringUtils.isNotBlank(scoped.getMobileNumber())) {
                List<String> uuids = userIdentityResolutionService.searchUserUuidsByMobile(
                        requestInfo, scoped.getMobileNumber(), scoped.getTenantId());
                if (!CollectionUtils.isEmpty(uuids)) {
                    scoped.setUserUuids(uuids);
                    scoped.setMobileNumber(null);
                }
            }
            return scoped;
        }

        throw new CustomException(TreePruningConstants.UNAUTHORIZED_SEARCH,
                "Caller is not authorized to search bookings");
    }

    private boolean hasEmployeeRole(org.egov.common.contract.request.User caller) {
        if (CollectionUtils.isEmpty(caller.getRoles())) {
            return false;
        }
        return caller.getRoles().stream()
                .filter(Objects::nonNull)
                .map(Role::getCode)
                .filter(StringUtils::isNotBlank)
                .anyMatch(code -> !TreePruningConstants.CITIZEN.equalsIgnoreCase(code.trim()));
    }

    /**
     * Returns the total count of Tree Pruning bookings matching the scoped search criteria.
     *
     * @param treePruningBookingSearchCriteria the search criteria
     * @param requestInfo                      the request info
     * @return matching booking count
     */
    @Override
    public Integer getApplicationsCount(TreePruningBookingSearchCriteria treePruningBookingSearchCriteria,
                                        RequestInfo requestInfo) {
        TreePruningBookingSearchCriteria scoped = scopeSearchCriteria(
                requestInfo, treePruningBookingSearchCriteria, true);
        return treePruningRepository.getApplicationsCount(scoped);
    }

    /**
     * Updates a Tree Pruning booking status and workflow for an authorized employee caller.
     *
     * @param treePruningRequest the booking update request
     * @param applicationStatus  optional target application status
     * @return the updated {@link TreePruningBookingDetail}
     */
    @Override
    public TreePruningBookingDetail updateTreePruningBooking(TreePruningBookingRequest treePruningRequest,
                                                             String applicationStatus) {
        String bookingNo = treePruningRequest.getTreePruningBookingDetail().getBookingNo();
        log.info("Updating booking for booking no: {}", bookingNo);

        if (bookingNo == null) {
            throw new CustomException("INVALID_BOOKING_CODE",
                    "Booking no not valid. Failed to update booking status for : " + bookingNo);
        }

        if (treePruningRequest.getTreePruningBookingDetail().getWorkflow() != null) {
            State state = workflowService.updateWorkflowStatus(null, treePruningRequest);
            enrichmentService.enrichTreePruningBookingUponUpdate(state.getApplicationStatus(), treePruningRequest);

            if (TreePruningConstants.ACTION_APPROVE
                    .equals(treePruningRequest.getTreePruningBookingDetail().getWorkflow().getAction())) {
                demandService.createDemand(treePruningRequest);
            }
        }

        if (treePruningRequest.getRequestInfo() != null
                && treePruningRequest.getRequestInfo().getUserInfo() != null
                && TreePruningConstants.CITIZEN.equalsIgnoreCase(treePruningRequest.getRequestInfo().getUserInfo().getType())) {
            throw new CustomException(TreePruningConstants.UNAUTHORIZED_UPDATE,
                    "Only employees are allowed to update booking status");
        }
        log.info("Payment request is null, updating Tree Pruning booking without payment");
        treePruningRequest.getTreePruningBookingDetail().setAdditionalDetails(null);
        treePruningRepository.updateTreePruningBooking(buildSanitizedKafkaRequest(treePruningRequest));

        return treePruningRequest.getTreePruningBookingDetail();
    }

    /**
     * Updates a Tree Pruning booking after a payment event is received.
     *
     * @param paymentRequest    the payment event payload
     * @param applicationStatus the target booking status
     */
    @Override
    public void updateTreePruningBooking(PaymentRequest paymentRequest, String applicationStatus) {
        TreePruningBookingDetail treePruningDetail = null;
        if (paymentRequest != null) {
            try {
                String consumerCode = paymentRequest.getPayment().getPaymentDetails().get(0).getBill().getConsumerCode();
                treePruningDetail = treePruningRepository
                        .getTreePruningBookingDetails(
                                TreePruningBookingSearchCriteria.builder().bookingNo(consumerCode).build())
                        .stream().findFirst().orElse(null);
                log.info("Processing payment update for consumerCode: {}, found={}", consumerCode, treePruningDetail != null);
                if (treePruningDetail == null) {
                    log.info("Application not found in consumer class while updating status");
                } else {
                    treePruningDetail.getAuditDetails()
                            .setLastModifiedBy(paymentRequest.getRequestInfo().getUserInfo().getUuid());
                    treePruningDetail.getAuditDetails().setLastModifiedTime(System.currentTimeMillis());
                    treePruningDetail.setBookingStatus(applicationStatus);
                    treePruningDetail.setPaymentDate(System.currentTimeMillis());

                    TreePruningBookingRequest updatedTreePruningRequest = TreePruningBookingRequest.builder()
                            .requestInfo(paymentRequest.getRequestInfo()).treePruningBookingDetail(treePruningDetail).build();

                    log.info("Publishing booking status update for bookingNo: {}", treePruningDetail.getBookingNo());
                    treePruningRepository.updateTreePruningBooking(updatedTreePruningRequest);
                }
            }
            catch (Exception e) {
                log.error("Error while updating Tree Pruning booking: {}", e.getMessage(), e);
                throw new CustomException("UPDATE_FAILED", "Failed to update Tree Pruning booking");
            }

        }
    }

}
