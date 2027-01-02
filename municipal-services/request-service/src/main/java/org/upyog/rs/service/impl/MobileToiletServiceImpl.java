package org.upyog.rs.service.impl;

import digit.models.coremodels.PaymentRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.upyog.rs.config.RequestServiceConfiguration;
import org.upyog.rs.constant.RequestServiceConstants;
import org.upyog.rs.repository.RequestServiceRepository;
import org.upyog.rs.service.*;
import org.upyog.rs.util.RequestServiceUtil;
import org.upyog.rs.web.models.ApplicantDetail;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.postgresql.util.PGobject;
import org.upyog.rs.web.models.Workflow;
import org.upyog.rs.web.models.mobileToilet.MobileToiletBookingDetail;
import org.upyog.rs.web.models.mobileToilet.MobileToiletBookingRequest;
import org.upyog.rs.web.models.mobileToilet.MobileToiletBookingSearchCriteria;
import org.upyog.rs.web.models.workflow.State;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Service implementation for managing mobile toilet booking lifecycle operations
 * including creation, search, detail search, and workflow status updates.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class MobileToiletServiceImpl implements MobileToiletService{

    private final EnrichmentService enrichmentService;

    private final RequestServiceRepository requestServiceRepository;

    private final WorkflowService workflowService;

    private final DemandService demandService;

    private final RequestServiceConfiguration config;

    private final UserService userService;

    private final UserIdentityResolutionService userIdentityResolutionService;

    private final EncryptionService encryptionService;

    /**
     * Creates a new mobile toilet booking request, resolving citizen identity and address
     * references in {@code egov-user}, encrypting sensitive fields, and persisting via Kafka.
     *
     * @param mobileToiletRequest the mobile toilet booking creation request
     * @return the created {@link MobileToiletBookingDetail}
     */
    @Override
    @SuppressWarnings({ "java:S112", "java:S5411" })
    public MobileToiletBookingDetail createNewMobileToiletBookingRequest(MobileToiletBookingRequest mobileToiletRequest) {

        log.info("Create Mobile Toilet booking for user : {}",
                mobileToiletRequest.getRequestInfo().getUserInfo().getUuid());

        MobileToiletBookingDetail inputDetail = mobileToiletRequest.getMobileToiletBookingDetail();
        RequestServiceUtil.validateBookingCreateInput(mobileToiletRequest.getRequestInfo(),
                inputDetail.getAddressId(), inputDetail.getAddress(), inputDetail.getUserUuid(),
                inputDetail.getApplicantDetail(), inputDetail.getAdditionalInfo());

        enrichmentService.enrichCreateMobileToiletRequest(mobileToiletRequest);

        workflowService.updateMTWorkflowStatus(null, mobileToiletRequest);

        // Get the uuid of User from user registry
        String originalAltMobile = mobileToiletRequest.getMobileToiletBookingDetail().getAlternateMobileNo();
        Object originalAdditionalInfo = mobileToiletRequest.getMobileToiletBookingDetail().getAdditionalInfo();
        try {
            RequestInfo requestInfo = mobileToiletRequest.getRequestInfo();
            MobileToiletBookingDetail detail = mobileToiletRequest.getMobileToiletBookingDetail();
            String tenantId = detail.getTenantId();
            ApplicantDetail applicantDetail = detail.getApplicantDetail();
            // Resolve citizen UUID and addressId in egov-user, then encrypt sensitive fields before Kafka persistence
            String resolvedUuid = userIdentityResolutionService.resolveUserUuid(
                    requestInfo, tenantId, detail.getUserUuid(), applicantDetail);
            detail.setUserUuid(resolvedUuid);
            detail.setApplicantUuid(resolvedUuid);
            Long resolvedAddressId = userIdentityResolutionService.resolveAddressId(
                    requestInfo, tenantId, resolvedUuid, detail.getAddressId(), detail.getAddress());
            detail.setAddressId(resolvedAddressId);
            if (detail.getLocalityCode() == null && resolvedAddressId != null) {
                userService.enrichBookingWithUserDetails(detail,
                        MobileToiletBookingSearchCriteria.builder().tenantId(tenantId).build());
                if (detail.getAddress() != null && detail.getAddress().getLocality() != null) {
                    detail.setLocalityCode(detail.getAddress().getLocality());
                }
            }
            if (detail.getAlternateMobileNo() != null) {
                detail.setAlternateMobileNo(String.valueOf(encryptionService.encrypt(detail.getAlternateMobileNo())));
            }
            if (detail.getAdditionalInfo() != null) {
                detail.setAdditionalInfo(encryptionService.encrypt(detail.getAdditionalInfo()));
            }

        } catch (CustomException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error fetching or creating user: " + e.getMessage(), e);
            throw new CustomException(RequestServiceConstants.ERR_USER_RESOLUTION_FAILED,
                    "Failed to fetch/create user: " + e.getMessage());
        }

        // Strip plaintext applicantDetail/address PII from Kafka payload (references only)
        mobileToiletRequest.getMobileToiletBookingDetail().setApplicantDetail(null);
        mobileToiletRequest.getMobileToiletBookingDetail().setAddress(null);

		requestServiceRepository.saveMobileToiletBooking(mobileToiletRequest);

        // Clear raw ciphertext from the create response
        mobileToiletRequest.getMobileToiletBookingDetail().setAlternateMobileNo(originalAltMobile);
        mobileToiletRequest.getMobileToiletBookingDetail().setAdditionalInfo(originalAdditionalInfo);

        return mobileToiletRequest.getMobileToiletBookingDetail();
    }

    /**
     * Searches mobile toilet bookings, optionally enriching user/address details and decrypting sensitive fields.
     *
     * @param requestInfo                       the request metadata
     * @param mobileToiletBookingSearchCriteria the search criteria
     * @param detailSearch                      {@code true} for {@code /_detailsearch}, {@code false} for summary
     * @return list of matching {@link MobileToiletBookingDetail}
     */
    @Override
    @SuppressWarnings("java:S5411")
    public List<MobileToiletBookingDetail> getMobileToiletBookingDetails(RequestInfo requestInfo,
                                                                       MobileToiletBookingSearchCriteria mobileToiletBookingSearchCriteria) {
        return getMobileToiletBookingDetails(requestInfo, mobileToiletBookingSearchCriteria, false);
    }

    /**
     * Searches mobile toilet bookings, optionally enriching user/address details and decrypting sensitive fields.
     *
     * @param requestInfo                       the request metadata
     * @param mobileToiletBookingSearchCriteria the search criteria
     * @param detailSearch                      {@code true} for {@code /_detailsearch}, {@code false} for summary
     * @return list of matching {@link MobileToiletBookingDetail}
     */
    @Override
    @SuppressWarnings("java:S5411")
    public List<MobileToiletBookingDetail> getMobileToiletBookingDetails(RequestInfo requestInfo,
                                                                       MobileToiletBookingSearchCriteria mobileToiletBookingSearchCriteria,
                                                                       boolean detailSearch) {
        if (requestInfo == null || requestInfo.getUserInfo() == null
                || !StringUtils.isNotBlank(requestInfo.getUserInfo().getType())) {
            throw new CustomException("INVALID_CALLER", "Caller user info or type is missing in RequestInfo");
        }
        String callerType = requestInfo.getUserInfo().getType();
        if (!applySearchScoping(requestInfo, mobileToiletBookingSearchCriteria)) {
            return new ArrayList<>();
        }

        /*
         * Retrieve mobile Toilet booking details from the repository based on search criteria and
         * and give the data already retrieved to the repository layer
         */

        List<MobileToiletBookingDetail> applications = requestServiceRepository
                .getMobileToiletBookingDetails(mobileToiletBookingSearchCriteria);

        /**
         * Check if the retrieved list is empty using Spring's CollectionUtils Prevents
         * potential null pointer exceptions by returning an empty list Ensures
         * consistent return type and prevents calling methods from handling null
         */
        if (CollectionUtils.isEmpty(applications)) {
            return new ArrayList<>();
        }
        if (!detailSearch) {
            boolean isEmployee = !RequestServiceConstants.CITIZEN.equalsIgnoreCase(callerType);
            List<MobileToiletBookingDetail> summaries = new ArrayList<>(applications.size());
            for (MobileToiletBookingDetail b : applications) {
                userService.enrichBookingWithUserDetails(b, mobileToiletBookingSearchCriteria);
                String mobile = b.getMobileNumber();
                if (isEmployee && mobile != null && mobile.length() > 4) {
                    mobile = "*".repeat(mobile.length() - 4) + mobile.substring(mobile.length() - 4);
                }
                summaries.add(MobileToiletBookingDetail.builder()
                        .tenantId(b.getTenantId())
                        .bookingNo(b.getBookingNo())
                        .mobileNumber(mobile)
                        .localityCode(b.getLocalityCode())
                        .bookingStatus(b.getBookingStatus())
                        .applicantDetail(b.getApplicantDetail() != null
                                ? ApplicantDetail.builder().name(b.getApplicantDetail().getName()).build()
                                : null)
                        .build());
            }
            return summaries;
        }

        // Enrich each booking with user details and decrypt sensitive fields
            List<String> ciphertexts = new ArrayList<>();
            for (MobileToiletBookingDetail booking : applications) {
                userService.enrichBookingWithUserDetails(booking, mobileToiletBookingSearchCriteria);
                if (booking.getAlternateMobileNo() != null) {
                    ciphertexts.add(booking.getAlternateMobileNo());
                }
                if (booking.getAdditionalInfo() != null) {
                    Object rawAdditionalInfo = booking.getAdditionalInfo();
                    String rawStr = rawAdditionalInfo instanceof PGobject pgObj
                            ? pgObj.getValue()
                            : String.valueOf(rawAdditionalInfo);
                    if (rawStr != null) {
                        if (rawStr.length() >= 2 && rawStr.startsWith("\"") && rawStr.endsWith("\"")) {
                            rawStr = rawStr.substring(1, rawStr.length() - 1);
                        }
                        ciphertexts.add(rawStr);
                    }
                }
            }
            if (!ciphertexts.isEmpty()) {
                List<String> decrypted = encryptionService.decryptBatch(ciphertexts);
                int idx = 0;
                ObjectMapper mapper = new ObjectMapper();
                for (MobileToiletBookingDetail booking : applications) {
                    if (booking.getAlternateMobileNo() != null && idx < decrypted.size()) {
                        booking.setAlternateMobileNo(decrypted.get(idx++));
                    }
                    if (booking.getAdditionalInfo() != null && idx < decrypted.size()) {
                        String decryptedInfo = decrypted.get(idx++);
                        try {
                            booking.setAdditionalInfo(mapper.readTree(decryptedInfo));
                        } catch (Exception e) {
                            booking.setAdditionalInfo(decryptedInfo);
                        }
                    }
                }
            }
        return applications;
    }

    /**
     * Returns the total count of mobile toilet bookings matching the search criteria for the caller.
     *
     * @param mobileToiletBookingSearchCriteria the search criteria
     * @param requestInfo                       the request metadata
     * @return matching booking count
     */
    @Override
    public Integer getApplicationsCount(MobileToiletBookingSearchCriteria mobileToiletBookingSearchCriteria,
                                        RequestInfo requestInfo) {
        if (requestInfo == null || requestInfo.getUserInfo() == null
                || !StringUtils.isNotBlank(requestInfo.getUserInfo().getType())) {
            throw new CustomException("INVALID_CALLER", "Caller user info or type is missing in RequestInfo");
        }
        if (!applySearchScoping(requestInfo, mobileToiletBookingSearchCriteria)) {
            return 0;
        }
        mobileToiletBookingSearchCriteria.setCountCall(true);
        Integer bookingCount = 0;

        mobileToiletBookingSearchCriteria = addCreatedByMeToCriteria(mobileToiletBookingSearchCriteria, requestInfo);
        bookingCount = requestServiceRepository.getApplicationsCount(mobileToiletBookingSearchCriteria);

        return bookingCount;
    }

    private boolean applySearchScoping(RequestInfo requestInfo, MobileToiletBookingSearchCriteria criteria) {
        String callerType = requestInfo.getUserInfo().getType();
        if (RequestServiceConstants.CITIZEN.equalsIgnoreCase(callerType)) {
            if (criteria.getMobileNumber() != null && !criteria.getMobileNumber().isEmpty()) {
                throw new CustomException("UNAUTHORIZED_SEARCH_PARAM",
                        "Citizen callers cannot search by mobileNumber");
            }
            criteria.setUserUuids(Collections.singletonList(requestInfo.getUserInfo().getUuid()));
        } else if (criteria.getMobileNumber() != null) {
            List<String> resolvedUuids = userIdentityResolutionService.searchUserUuidsByMobile(
                    requestInfo, criteria.getTenantId(), criteria.getMobileNumber());
            criteria.setMobileNumber(null);
            if (CollectionUtils.isEmpty(resolvedUuids)) {
                return false;
            }
            criteria.setUserUuids(resolvedUuids);
        }
        return true;
    }

    private MobileToiletBookingSearchCriteria addCreatedByMeToCriteria(MobileToiletBookingSearchCriteria criteria,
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
        /**
         * Citizen can see booking details only booked by him
         */
        List<String> uuids = new ArrayList<>();
        if (roles.contains(RequestServiceConstants.CITIZEN)
                && !StringUtils.isEmpty(requestInfo.getUserInfo().getUuid())) {
            uuids.add(requestInfo.getUserInfo().getUuid());
            criteria.setCreatedBy(uuids);
            log.debug("loading data of created and by me" + uuids.toString());
        }
        return criteria;
    }

    /**
     * Updates a mobile toilet booking status and workflow.
     *
     * @param mobileToiletRequest the mobile toilet booking update request
     * @param applicationStatus   optional application status
     * @return the updated {@link MobileToiletBookingDetail}
     */
    @Override
    public MobileToiletBookingDetail updateMobileToiletBooking(MobileToiletBookingRequest mobileToiletRequest,
                                                              String applicationStatus) {

        // Enforce employee-only status updates on /_update (fail closed if caller is missing)
        if (mobileToiletRequest.getRequestInfo() == null
                || mobileToiletRequest.getRequestInfo().getUserInfo() == null
                || !StringUtils.isNotBlank(
                        mobileToiletRequest.getRequestInfo().getUserInfo().getType())) {
            throw new CustomException("INVALID_CALLER", "Caller user info or type is missing in RequestInfo");
        }
        if (RequestServiceConstants.CITIZEN.equalsIgnoreCase(
                        mobileToiletRequest.getRequestInfo().getUserInfo().getType())) {
            Workflow workflow = mobileToiletRequest.getMobileToiletBookingDetail().getWorkflow();
            String action = workflow != null ? workflow.getAction() : null;
            if (!RequestServiceConstants.WF_ACTION_PAY.equalsIgnoreCase(action)
                    && !RequestServiceConstants.WF_ACTION_SUBMIT_FEEDBACK_UPDATE.equalsIgnoreCase(action)) {
                throw new CustomException(RequestServiceConstants.ERR_UNAUTHORIZED_UPDATE,
                        "Citizens are only authorized to perform PAY or SUBMIT_FEEDBACK actions");
            }
        }
        String bookingNo = mobileToiletRequest.getMobileToiletBookingDetail().getBookingNo();
        log.info("Updating booking for booking no: {}", bookingNo);

        if (bookingNo == null) {
            throw new CustomException("INVALID_BOOKING_CODE",
                    "Booking no not valid. Failed to update booking status for : " + bookingNo);
        }

        // If no payment request, update workflow status and process booking request
        if (mobileToiletRequest.getMobileToiletBookingDetail().getWorkflow() != null) {
            State state = workflowService.updateMTWorkflowStatus(null, mobileToiletRequest);
            enrichmentService.enrichMobileToiletBookingUponUpdate(state.getApplicationStatus(), mobileToiletRequest);

            // If action is APPROVE, create demand
            if (RequestServiceConstants.ACTION_APPROVE
                    .equals(mobileToiletRequest.getMobileToiletBookingDetail().getWorkflow().getAction())) {
                demandService.createMTDemand(mobileToiletRequest);
            }
        }

        requestServiceRepository.updateMobileToiletBooking(mobileToiletRequest);

        Workflow workflow = mobileToiletRequest.getMobileToiletBookingDetail().getWorkflow();

        if (workflow != null && mobileToiletRequest.getMobileToiletBookingDetail().getWorkflow().getAction()
                .equalsIgnoreCase(RequestServiceConstants.WF_ACTION_SUBMIT_FEEDBACK)) {
            log.info("Processing feedback submission for booking no: {}", bookingNo);
            handleRSSubmitFeeback(mobileToiletRequest);
        }

        if (workflow != null && mobileToiletRequest.getMobileToiletBookingDetail().getWorkflow().getAction()
                .equalsIgnoreCase(RequestServiceConstants.WF_ACTION_REJECTED_BY_VENDOR)) {
            log.info("Processing rejection by vendor for booking no: {}", bookingNo);
            handleRejectedByVendor(mobileToiletRequest);
        }

        return mobileToiletRequest.getMobileToiletBookingDetail();
    }

    @Override
    public void updateMobileToiletBooking(PaymentRequest paymentRequest, String applicationStatus) {
         log.info("Payment request: {}", paymentRequest);

        MobileToiletBookingDetail mobileToiletDetail=null;
        // Handle the payment request and update the mobile Toilet booking if applicable
        if (paymentRequest != null) {
            try{
                String consumerCode = paymentRequest.getPayment().getPaymentDetails().get(0).getBill().getConsumerCode();
                mobileToiletDetail = requestServiceRepository
                        .getMobileToiletBookingDetails(
                                MobileToiletBookingSearchCriteria.builder().bookingNo(consumerCode).build())
                        .stream().findFirst().orElse(null);
                log.info("Mobile toilet booking detail: {}", mobileToiletDetail);
                log.info("Consumer code: {}", consumerCode);

                if (mobileToiletDetail == null) {
                    log.info("Application not found in consumer class while updating status");
                }
                else {
                    // Update the booking details
                    mobileToiletDetail.getAuditDetails()
                            .setLastModifiedBy(paymentRequest.getRequestInfo().getUserInfo().getUuid());
                    mobileToiletDetail.getAuditDetails().setLastModifiedTime(System.currentTimeMillis());
                    mobileToiletDetail.setBookingStatus(applicationStatus);
                    mobileToiletDetail.setPaymentDate(System.currentTimeMillis());

                    // Update mobile toilet booking request
                    MobileToiletBookingRequest updatedMobileToiletRequest = MobileToiletBookingRequest.builder()
                            .requestInfo(paymentRequest.getRequestInfo()).mobileToiletBookingDetail(mobileToiletDetail).build();

                    log.info("Mobile Toilet Request to update application status in consumer: {}", updatedMobileToiletRequest);
                    requestServiceRepository.updateMobileToiletBooking(updatedMobileToiletRequest);
                }
            }
            catch (Exception e) {
                log.error("Error while updating mobile toilet booking: {}", e.getMessage(), e);
                throw new CustomException("UPDATE_FAILED", "Failed to update mobile toilet booking");
            }
        }
        log.info("final object {}", mobileToiletDetail);
    }

    private void handleRSSubmitFeeback(MobileToiletBookingRequest mobileToiletRequest) {
        log.info("Handling mobile Toilet Submit Feedback for request: {}", mobileToiletRequest);
        User citizen = mobileToiletRequest.getRequestInfo().getUserInfo();
        if (!citizen.getUuid().equalsIgnoreCase(mobileToiletRequest.getRequestInfo().getUserInfo().getUuid())) {
            throw new CustomException("Rating Error", " Only owner of the application can submit the feedback !.");
        }
        if (mobileToiletRequest.getMobileToiletBookingDetail().getWorkflow().getRating() == null) {
            throw new CustomException("Rating Error", " Rating has to be provided!");

        } else if (config.getAverageRatingCommentMandatory() != null
                && Integer.parseInt(config.getAverageRatingCommentMandatory()) > mobileToiletRequest
                .getMobileToiletBookingDetail().getWorkflow().getRating()) {

            throw new CustomException("Rating Error", " Comment mandatory for rating "
                    + mobileToiletRequest.getMobileToiletBookingDetail().getWorkflow().getRating());
        }

    }
    private void handleRejectedByVendor(MobileToiletBookingRequest mobileToiletRequest) {
        log.info("Handling rejected by vendor for request: {}", mobileToiletRequest);
        MobileToiletBookingDetail toiletRequest = mobileToiletRequest.getMobileToiletBookingDetail();
        toiletRequest.setVendorId(null);

        Workflow workflow = toiletRequest.getWorkflow();
        if ((StringUtils.isBlank(workflow.getComments()))) {
            throw new CustomException("", " Comment is mandatory to reject the request for vendor.");
        }
    }

}
