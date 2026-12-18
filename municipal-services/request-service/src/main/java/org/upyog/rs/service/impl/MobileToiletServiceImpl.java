package org.upyog.rs.service.impl;

import digit.models.coremodels.PaymentRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.upyog.rs.config.RequestServiceConfiguration;
import org.upyog.rs.constant.RequestServiceConstants;
import org.upyog.rs.repository.RequestServiceRepository;
import org.upyog.rs.service.*;
import org.upyog.rs.web.models.ApplicantDetail;
import org.upyog.rs.web.models.Workflow;
import org.upyog.rs.web.models.mobileToilet.MobileToiletBookingDetail;
import org.upyog.rs.web.models.mobileToilet.MobileToiletBookingRequest;
import org.upyog.rs.web.models.mobileToilet.MobileToiletBookingSearchCriteria;
import org.upyog.rs.web.models.workflow.State;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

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

    @Autowired(required = false)
    private UserIdentityResolutionService userIdentityResolutionService;

    @Autowired(required = false)
    private EncryptionService encryptionService;

    @Override
    @SuppressWarnings({ "java:S112", "java:S5411" })
    public MobileToiletBookingDetail createNewMobileToiletBookingRequest(MobileToiletBookingRequest mobileToiletRequest) {

        log.info("Create Mobile Toilet booking for user : " + mobileToiletRequest.getRequestInfo().getUserInfo().getUuid()
                + " for the request : " + mobileToiletRequest.getMobileToiletBookingDetail());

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
            if (userIdentityResolutionService != null) {
                String resolvedUuid = userIdentityResolutionService.resolveUserUuid(
                        requestInfo, tenantId, detail.getUserUuid(), applicantDetail);
                detail.setUserUuid(resolvedUuid);
                detail.setApplicantUuid(resolvedUuid);
                Long resolvedAddressId = detail.getAddressDetailId() != null
                        ? Long.valueOf(detail.getAddressDetailId())
                        : userIdentityResolutionService.resolveAddressId(
                                requestInfo, tenantId, resolvedUuid, detail.getAddressId(), detail.getAddress());
                detail.setAddressId(resolvedAddressId);
                if (encryptionService != null) {
                    if (detail.getAlternateMobileNo() != null) {
                        detail.setAlternateMobileNo(String.valueOf(encryptionService.encrypt(detail.getAlternateMobileNo())));
                    }
                    if (detail.getAdditionalInfo() != null) {
                        detail.setAdditionalInfo(encryptionService.encrypt(detail.getAdditionalInfo()));
                    }
                }
            }

        } catch (CustomException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error fetching or creating user: " + e.getMessage(), e);
            throw new RuntimeException("Failed to fetch/create user: " + e.getMessage(), e);
        }

		requestServiceRepository.saveMobileToiletBooking(mobileToiletRequest);

        // Clear raw ciphertext from the create response
        mobileToiletRequest.getMobileToiletBookingDetail().setAlternateMobileNo(originalAltMobile);
        mobileToiletRequest.getMobileToiletBookingDetail().setAdditionalInfo(originalAdditionalInfo);

        return mobileToiletRequest.getMobileToiletBookingDetail();
    }

    @Override
    @SuppressWarnings("java:S5411")
    public List<MobileToiletBookingDetail> getMobileToiletBookingDetails(RequestInfo requestInfo,
                                                                       MobileToiletBookingSearchCriteria mobileToiletBookingSearchCriteria) {
        return getMobileToiletBookingDetails(requestInfo, mobileToiletBookingSearchCriteria, false);
    }

    @Override
    @SuppressWarnings("java:S5411")
    public List<MobileToiletBookingDetail> getMobileToiletBookingDetails(RequestInfo requestInfo,
                                                                       MobileToiletBookingSearchCriteria mobileToiletBookingSearchCriteria,
                                                                       boolean detailSearch) {
        if (requestInfo != null && requestInfo.getUserInfo() != null) {
            String callerType = requestInfo.getUserInfo().getType();
            if (RequestServiceConstants.CITIZEN.equalsIgnoreCase(callerType)) {
                if (mobileToiletBookingSearchCriteria.getMobileNumber() != null
                        && !mobileToiletBookingSearchCriteria.getMobileNumber().isEmpty()) {
                    throw new CustomException("UNAUTHORIZED_SEARCH_PARAM",
                            "Citizen callers cannot search by mobileNumber");
                }
                mobileToiletBookingSearchCriteria.setUserUuids(
                        Collections.singletonList(requestInfo.getUserInfo().getUuid()));
            } else if (mobileToiletBookingSearchCriteria.getMobileNumber() != null
                    && userIdentityResolutionService != null) {
                List<String> resolvedUuids = userIdentityResolutionService.searchUserUuidsByMobile(
                        requestInfo, mobileToiletBookingSearchCriteria.getTenantId(),
                        mobileToiletBookingSearchCriteria.getMobileNumber());
                if (CollectionUtils.isEmpty(resolvedUuids)) {
                    return new ArrayList<>();
                }
                mobileToiletBookingSearchCriteria.setMobileNumber(null);
                mobileToiletBookingSearchCriteria.setUserUuids(resolvedUuids);
            }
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
            List<MobileToiletBookingDetail> summaries = new ArrayList<>(applications.size());
            for (MobileToiletBookingDetail b : applications) {
                summaries.add(MobileToiletBookingDetail.builder()
                        .bookingNo(b.getBookingNo())
                        .mobileNumber(b.getMobileNumber())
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
            }
            if (encryptionService != null && !ciphertexts.isEmpty()) {
                List<String> decrypted = encryptionService.decryptBatch(ciphertexts);
                int idx = 0;
                for (MobileToiletBookingDetail booking : applications) {
                    if (booking.getAlternateMobileNo() != null && idx < decrypted.size()) {
                        booking.setAlternateMobileNo(decrypted.get(idx++));
                    }
                }
            }
        return applications;
    }

    @Override
    public Integer getApplicationsCount(MobileToiletBookingSearchCriteria mobileToiletBookingSearchCriteria,
                                        RequestInfo requestInfo) {
        mobileToiletBookingSearchCriteria.setCountCall(true);
        Integer bookingCount = 0;

        mobileToiletBookingSearchCriteria = addCreatedByMeToCriteria(mobileToiletBookingSearchCriteria, requestInfo);
        bookingCount = requestServiceRepository.getApplicationsCount(mobileToiletBookingSearchCriteria);

        return bookingCount;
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

    @Override
    public MobileToiletBookingDetail updateMobileToiletBooking(MobileToiletBookingRequest mobileToiletRequest,
                                                              String applicationStatus) {

        // Enforce employee-only status updates on /_update
        if (mobileToiletRequest.getRequestInfo() != null
                && mobileToiletRequest.getRequestInfo().getUserInfo() != null
                && RequestServiceConstants.CITIZEN.equalsIgnoreCase(
                        mobileToiletRequest.getRequestInfo().getUserInfo().getType())) {
            throw new CustomException("UNAUTHORIZED_UPDATE",
                    "Only employees are authorized to update booking status");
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

        org.upyog.rs.web.models.Workflow workflow = toiletRequest.getWorkflow();
        if ((StringUtils.isBlank(workflow.getComments()))) {
            throw new CustomException("", " Comment is mandatory to reject the request for vendor.");
        }
    }

}
