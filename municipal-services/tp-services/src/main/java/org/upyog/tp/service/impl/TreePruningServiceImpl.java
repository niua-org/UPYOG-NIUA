package org.upyog.tp.service.impl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.upyog.tp.web.models.Address;

import org.apache.commons.lang.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.constant.TreePruningConstants;
import org.upyog.tp.repository.TreePruningRepository;
import org.upyog.tp.service.*;
import org.upyog.tp.web.models.Address;
import org.upyog.tp.web.models.ApplicantDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingRequest;
import org.upyog.tp.web.models.treePruning.TreePruningBookingSearchCriteria;
import org.upyog.tp.web.models.workflow.State;

import digit.models.coremodels.PaymentRequest;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class TreePruningServiceImpl implements TreePruningService {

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

    @Override
    public TreePruningBookingDetail createNewTreePruningBookingRequest(TreePruningBookingRequest treePruningRequest) {

        log.info("Create Tree Pruning booking for user : {}",
                treePruningRequest.getRequestInfo().getUserInfo().getUuid());

        enrichmentService.enrichCreateTreePruningRequest(treePruningRequest);

        workflowService.updateWorkflowStatus(null, treePruningRequest);

        TreePruningBookingDetail detail = treePruningRequest.getTreePruningBookingDetail();
        userIdentityResolutionService.resolveAndAuthorize(treePruningRequest.getRequestInfo(), detail);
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

        if (detail.getApplicantDetail() != null) {
            encryptApplicantFieldsIntoAdditionalDetails(detail);
        }

        treePruningRepository.saveTreePruningBooking(treePruningRequest);

        stripEncryptedFieldsFromAdditionalDetails(detail);

        return detail;
    }

    @Override
    public List<TreePruningBookingDetail> getTreePruningBookingDetails(RequestInfo requestInfo,
                                                                       TreePruningBookingSearchCriteria criteria) {
        scopeSearchCriteria(requestInfo, criteria);
        List<TreePruningBookingDetail> applications = treePruningRepository
                .getTreePruningBookingDetails(criteria);

        if (CollectionUtils.isEmpty(applications)) {
            return new ArrayList<>();
        }
        for (TreePruningBookingDetail booking : applications) {
            userService.enrichBookingWithUserDetails(booking, criteria);
        }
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
        scopeSearchCriteria(requestInfo, criteria);
        List<TreePruningBookingDetail> applications = treePruningRepository
                .getTreePruningBookingDetails(criteria);

        if (CollectionUtils.isEmpty(applications)) {
            return new ArrayList<>();
        }
        List<String> ciphertexts = new ArrayList<>();
        List<Consumer<String>> setters = new ArrayList<>();
        for (TreePruningBookingDetail booking : applications) {
            if (StringUtils.isNotBlank(booking.getApplicantUuid())
                    && StringUtils.isNotBlank(booking.getAddressDetailId())) {
                booking.setAddress(userIdentityResolutionService.fetchAddressById(
                        requestInfo, booking.getApplicantUuid(),
                        Long.valueOf(booking.getAddressDetailId()), booking.getTenantId()));
            }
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

    @SuppressWarnings("unchecked")
    private void encryptApplicantFieldsIntoAdditionalDetails(TreePruningBookingDetail detail) {
        ApplicantDetail applicant = detail.getApplicantDetail();
        Map<String, Object> additionalMap = detail.getAdditionalDetails() instanceof Map
                ? new LinkedHashMap<>((Map<String, Object>) detail.getAdditionalDetails())
                : new LinkedHashMap<>();
        if (StringUtils.isNotBlank(applicant.getEmailId())) {
            additionalMap.put("encryptedEmailId", tpEncryptionService.encrypt(applicant.getEmailId()));
        }
        if (StringUtils.isNotBlank(applicant.getAlternateNumber())) {
            additionalMap.put("encryptedAlternateNumber", tpEncryptionService.encrypt(applicant.getAlternateNumber()));
        }
        detail.setAdditionalDetails(additionalMap);
    }

    @SuppressWarnings("unchecked")
    private void stripEncryptedFieldsFromAdditionalDetails(TreePruningBookingDetail detail) {
        if (detail.getAdditionalDetails() instanceof Map<?, ?> rawMap) {
            Map<String, Object> cleaned = new LinkedHashMap<>((Map<String, Object>) rawMap);
            cleaned.remove("encryptedEmailId");
            cleaned.remove("encryptedAlternateNumber");
            detail.setAdditionalDetails(cleaned.isEmpty() ? null : cleaned);
        }
    }

    @SuppressWarnings("unchecked")
    private void collectEncryptedAdditionalDetails(TreePruningBookingDetail booking,
                                                   List<String> ciphertexts,
                                                   List<Consumer<String>> setters) {
        if (!(booking.getAdditionalDetails() instanceof Map<?, ?> rawMap)) {
            return;
        }
        Map<String, Object> additionalMap = new LinkedHashMap<>((Map<String, Object>) rawMap);
        if (booking.getApplicantDetail() == null) {
            booking.setApplicantDetail(new ApplicantDetail());
        }
        Object encEmail = additionalMap.remove("encryptedEmailId");
        if (encEmail != null && StringUtils.isNotBlank(String.valueOf(encEmail))) {
            ciphertexts.add(String.valueOf(encEmail));
            setters.add(val -> booking.getApplicantDetail().setEmailId(val));
        }
        Object encAlt = additionalMap.remove("encryptedAlternateNumber");
        if (encAlt != null && StringUtils.isNotBlank(String.valueOf(encAlt))) {
            ciphertexts.add(String.valueOf(encAlt));
            setters.add(val -> booking.getApplicantDetail().setAlternateNumber(val));
        }
        booking.setAdditionalDetails(additionalMap.isEmpty() ? null : additionalMap);
    }

    private void scopeSearchCriteria(RequestInfo requestInfo, TreePruningBookingSearchCriteria criteria) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            return;
        }
        String userType = requestInfo.getUserInfo().getType();
        if (TreePruningConstants.CITIZEN.equalsIgnoreCase(userType)) {
            if (StringUtils.isNotBlank(criteria.getMobileNumber())) {
                throw new CustomException("UNAUTHORIZED_SEARCH", "Citizen cannot search by mobile number");
            }
            String uuid = requestInfo.getUserInfo().getUuid();
            criteria.setUserUuids(Collections.singletonList(uuid));
            criteria.setCreatedBy(Collections.singletonList(uuid));
        } else if (StringUtils.isNotBlank(criteria.getMobileNumber())) {
            List<String> uuids = userIdentityResolutionService.searchUserUuidsByMobile(
                    requestInfo, criteria.getMobileNumber(), criteria.getTenantId());
            if (!CollectionUtils.isEmpty(uuids)) {
                criteria.setUserUuids(uuids);
                criteria.setMobileNumber(null);
            }
        }
    }

    @Override
    public Integer getApplicationsCount(TreePruningBookingSearchCriteria treePruningBookingSearchCriteria,
                                        RequestInfo requestInfo) {
        treePruningBookingSearchCriteria.setCountCall(true);

        treePruningBookingSearchCriteria = addCreatedByMeToCriteria(treePruningBookingSearchCriteria, requestInfo);
        return treePruningRepository.getApplicationsCount(treePruningBookingSearchCriteria);
    }

    private TreePruningBookingSearchCriteria addCreatedByMeToCriteria(TreePruningBookingSearchCriteria criteria,
                                                                      RequestInfo requestInfo) {
        if (requestInfo.getUserInfo() == null) {
            log.info("Request info is null returning criteira");
            return criteria;
        }
        List<String> roles = new ArrayList<>();
        for (Role role : requestInfo.getUserInfo().getRoles()) {
            roles.add(role.getCode());
        }
        log.info("user roles for searching : " + roles);
        List<String> uuids = new ArrayList<>();
        if (roles.contains(TreePruningConstants.CITIZEN)
                && !StringUtils.isEmpty(requestInfo.getUserInfo().getUuid())) {
            uuids.add(requestInfo.getUserInfo().getUuid());
            criteria.setCreatedBy(uuids);
            log.debug("loading data of created and by me" + uuids.toString());
        }
        return criteria;
    }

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
            throw new CustomException("UNAUTHORIZED_UPDATE", "Only employees are allowed to update booking status");
        }
        log.info("Payment request is null, updating Tree Pruning booking without payment");
        treePruningRepository.updateTreePruningBooking(treePruningRequest);

        return treePruningRequest.getTreePruningBookingDetail();
    }

    @Override
    public void updateTreePruningBooking(PaymentRequest paymentRequest, String applicationStatus) {
        log.info("Payment request: {}", paymentRequest);
        TreePruningBookingDetail treePruningDetail=null;
        if (paymentRequest != null) {
            try {
                String consumerCode = paymentRequest.getPayment().getPaymentDetails().get(0).getBill().getConsumerCode();
                treePruningDetail = treePruningRepository
                        .getTreePruningBookingDetails(
                                TreePruningBookingSearchCriteria.builder().bookingNo(consumerCode).build())
                        .stream().findFirst().orElse(null);
                log.info("Tree Pruning booking detail: {}", treePruningDetail);
                log.info("Consumer code: {}", consumerCode);
                if (treePruningDetail == null) {
                    log.info("Application not found in consumer class while updating status");
                } else{
                    treePruningDetail.getAuditDetails()
                            .setLastModifiedBy(paymentRequest.getRequestInfo().getUserInfo().getUuid());
                    treePruningDetail.getAuditDetails().setLastModifiedTime(System.currentTimeMillis());
                    treePruningDetail.setBookingStatus(applicationStatus);
                    treePruningDetail.setPaymentDate(System.currentTimeMillis());

                    log.info("Tree Pruning detail after updating booking status: {}", treePruningDetail);

                    TreePruningBookingRequest updatedTreePruningRequest = TreePruningBookingRequest.builder()
                            .requestInfo(paymentRequest.getRequestInfo()).treePruningBookingDetail(treePruningDetail).build();

                    log.info("Tree Pruning Request to update application status in consumer: {}", updatedTreePruningRequest);
                    treePruningRepository.updateTreePruningBooking(updatedTreePruningRequest);
                }
            }
            catch (Exception e) {
                log.error("Error while updating Tree Pruning booking: {}", e.getMessage(), e);
                throw new CustomException("UPDATE_FAILED", "Failed to update Tree Pruning booking");
            }

        }
        log.info("final object {}", treePruningDetail);
    }

}
