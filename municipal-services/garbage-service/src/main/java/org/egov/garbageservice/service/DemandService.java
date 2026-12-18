package org.egov.garbageservice.service;

import org.egov.garbageservice.web.models.garbage.ApplicantDetail;
import org.egov.garbageservice.web.models.garbage.GarbageApplication;
import org.egov.garbageservice.web.models.garbage.GarbageMonthlyRentPayment;
import org.egov.garbageservice.web.models.garbage.GarbageRequest;
import org.egov.garbageservice.web.models.garbage.GarbageBillGenerate;
import org.egov.garbageservice.web.models.garbage.AuditDetails;
import org.springframework.util.CollectionUtils;
import org.egov.garbageservice.repository.GarbageRepository;

import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.garbageservice.config.GarbageServiceConfig;
import org.egov.garbageservice.web.models.billing.Demand;
import org.egov.garbageservice.web.models.billing.DemandDetail;
import org.egov.garbageservice.web.models.garbage.AmountCalculationResult;
import org.egov.garbageservice.kafka.Producer;
import org.egov.garbageservice.repository.DemandRepository;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.commons.lang3.StringUtils;
import org.egov.garbageservice.util.GrbgConstants;
import org.egov.garbageservice.util.GrbgUtils;
import org.egov.garbageservice.util.MdmsUtil;
import org.egov.garbageservice.util.ServiceConstants;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * Creates and updates billing demands for garbage rent, penalty, and rebate.
 */
@Service
@Slf4j
public class DemandService {

    @Autowired
    private GarbageCalculationService calculationService;



    @Autowired
    private DemandRepository demandRepository;

    @Autowired
    private Producer producer;

    @Autowired
    private GarbageServiceConfig config;

    @Autowired
    private MdmsUtil mdmsUtil;

    @Autowired
    private GarbageRepository garbageRepository;

    @Autowired
    private NotificationService notificationService;

    /**
     * Generates a monthly billing demand for the specified garbage application.
     *
     * <p>The demand generation process follows these steps:
     * <ol>
     *   <li>Calculates the billing period for the current month.</li>
     *   <li>Checks if a demand already exists for the given period to prevent duplicates.</li>
     *   <li>Calculates the current month's fee, including applicable rebates, via {@link GarbageCalculationService}.</li>
     *   <li>Retrieves any previous unpaid demands to calculate cumulative rental fees and penalties.</li>
     *   <li>Assembles the {@link DemandDetail} elements (tax, penalty, and rebate).</li>
     *   <li>Saves the new demand and optionally updates the history of unpaid demands.</li>
     *   <li>Logs the generation event to Kafka for asynchronous tracking.</li>
     *   <li>Updates the garbage application with the new due date and pending payment status, archives previous disconnection history, and publishes the update.</li>
     * </ol>
     *
     * @param requestInfo    the contextual information for the API request
     * @param garbageApplication the {@link GarbageApplication} for which the demand is being generated
     * @param billingDate    the date for which the billing cycle applies
     */

    public boolean generateDemand(RequestInfo requestInfo,
                                  GarbageApplication garbageApplication,
                                  LocalDate billingDate) {

        String consumerCode = garbageApplication.getApplicationNo();
        if (StringUtils.isBlank(consumerCode)) {
            throw new IllegalArgumentException("applicationNo is required for demand generation");
        }

        LocalDate periodFrom = billingDate;
        LocalDate periodTo = billingDate.plusMonths(1).minusDays(1);

        String userUuid =
                requestInfo.getUserInfo() != null
                        ? requestInfo.getUserInfo().getUuid()
                        : GrbgConstants.USER_TYPE_SYSTEM;

        long now = System.currentTimeMillis();

        List<Demand> existingDemands =
                demandRepository.searchAllDemands(
                        requestInfo,
                        garbageApplication.getTenantId(),
                        consumerCode,
                        config.getBusinessService(),
                        false);

        boolean alreadyGenerated =
                existingDemands.stream()
                        .anyMatch(d ->
                                d.getTaxPeriodFrom().equals(convertToTimestamp(periodFrom))
                                        && d.getTaxPeriodTo().equals(convertToTimestamp(periodTo)));

        if (alreadyGenerated) {
            log.info(
                    "Demand already exists for garbage application {}, period {} to {}",
                    consumerCode,
                    periodFrom,
                    periodTo);
            updateDisconnectionHistory(garbageApplication, userUuid, requestInfo);
            return false;
        }

        AmountCalculationResult currentAmount =
                calculationService.calculateAmount(requestInfo, garbageApplication);

        log.info(
                "Generating demand for garbage application {}, period {} to {}, amount {}",
                consumerCode,
                periodFrom,
                periodTo,
                currentAmount.getPayableAmount()
        );

        List<Demand> unpaidDemands =
                demandRepository.searchAllDemands(
                        requestInfo,
                        garbageApplication.getTenantId(),
                        consumerCode,
                        config.getBusinessService(),
                        true);

        BigDecimal rentalFeeAmount;
        BigDecimal penaltyAmount = BigDecimal.ZERO;
        BigDecimal finalAmount;

        List<Demand> demandsToUpdate =
                Collections.emptyList();

        if (!unpaidDemands.isEmpty()) {

            BigDecimal previousUnpaid =
                    unpaidDemands.stream()
                            .flatMap(d -> d.getDemandDetails().stream())
                            .map(detail -> {
                                BigDecimal tax = detail.getTaxAmount() != null ? detail.getTaxAmount() : BigDecimal.ZERO;
                                BigDecimal collected = detail.getCollectionAmount() != null ? detail.getCollectionAmount() : BigDecimal.ZERO;
                                BigDecimal outstanding = tax.subtract(collected);
                                return outstanding.signum() < 0 ? BigDecimal.ZERO : outstanding;
                            })
                            .reduce(BigDecimal.ZERO, BigDecimal::add);

            rentalFeeAmount =
                    previousUnpaid.add(currentAmount.getPayableAmount());

            BigDecimal penaltyRate = mdmsUtil.getPenaltyRate(requestInfo, garbageApplication.getTenantId());
            penaltyAmount =
                    previousUnpaid
                            .multiply(penaltyRate)
                            .setScale(0, RoundingMode.HALF_UP);

            finalAmount =
                    rentalFeeAmount.add(penaltyAmount .setScale(0, RoundingMode.HALF_UP));

            demandsToUpdate = unpaidDemands;

            log.info(
                    "Penalty applied. Previous unpaid={}, current={}, penalty={}, total={}",
                    previousUnpaid,
                    currentAmount,
                    penaltyAmount,
                    finalAmount
            );

        } else {
            finalAmount = currentAmount.getPayableAmount();
        }


        String payerUuid = StringUtils.isNotBlank(garbageApplication.getTenantUuid())
                ? garbageApplication.getTenantUuid()
                : garbageApplication.getOwnerUuid();

        ApplicantDetail primaryOwner = !CollectionUtils.isEmpty(garbageApplication.getApplicantDetails())
                ? garbageApplication.getApplicantDetails().get(0)
                : null;
        User payer = User.builder()
                .uuid(payerUuid)
                .name(primaryOwner != null ? primaryOwner.getApplicantName() : null)
                .emailId(primaryOwner != null ? primaryOwner.getEmailId() : null)
                .mobileNumber(primaryOwner != null ? primaryOwner.getMobileNumber() : null)
                .tenantId(garbageApplication.getTenantId())
                .build();

        List<DemandDetail> demandDetails =
                new LinkedList<>();

        demandDetails.add(
                DemandDetail.builder()
                        .taxHeadMasterCode(ServiceConstants.GRBG_TAX_HEAD_CODE)
                        .taxAmount(currentAmount.getTotalAmount().setScale(0, RoundingMode.HALF_UP))
                        .collectionAmount(BigDecimal.ZERO)
                        .tenantId(garbageApplication.getTenantId())
                        .build()
        );

        if (penaltyAmount.compareTo(BigDecimal.ZERO) > 0) {

            demandDetails.add(
                    DemandDetail.builder()
                            .taxHeadMasterCode(ServiceConstants.GRBG_PENALTY_FEE)
                            .taxAmount(penaltyAmount.setScale(0, RoundingMode.HALF_UP))
                            .collectionAmount(BigDecimal.ZERO)
                            .tenantId(garbageApplication.getTenantId())
                            .build()
            );
        }

        if (currentAmount.getRebateAmount().compareTo(BigDecimal.ZERO) > 0) {
            demandDetails.add(
                    DemandDetail.builder()
                            .taxHeadMasterCode(ServiceConstants.GRBG_REBATE_FEE)
                            .taxAmount(currentAmount.getRebateAmount().negate().setScale(0, RoundingMode.HALF_UP))
                            .collectionAmount(BigDecimal.ZERO)
                            .tenantId(garbageApplication.getTenantId())
                            .build()
            );
        }

        Demand demand = Demand.builder()
                .consumerCode(consumerCode)
                .demandDetails(demandDetails)
                .payer(payer)
                .tenantId(garbageApplication.getTenantId())
                .taxPeriodFrom(convertToTimestamp(periodFrom))
                .taxPeriodTo(convertToTimestamp(periodTo))
                .consumerType(config.getModuleName())
                .businessService(config.getBusinessService())
                .build();

        if (!demandsToUpdate.isEmpty()) {
            demandRepository.updateDemand(
                    requestInfo,
                    demandsToUpdate);
        }

        List<Demand> savedDemands = demandRepository.saveDemand(
                requestInfo,
                Collections.singletonList(demand));
        String demandId = (savedDemands != null && !savedDemands.isEmpty() && savedDemands.get(0) != null)
                ? savedDemands.get(0).getId()
                : null;

        GarbageBillGenerate billLog =
                GarbageBillGenerate.builder()
                        .id(UUID.randomUUID().toString())
                        .garbageId(garbageApplication.getId())
                        .tenantId(garbageApplication.getTenantId())
                        .billingDate(billingDate)
                        .billingPeriodFrom(convertToTimestamp(periodFrom))
                        .billingPeriodTo(convertToTimestamp(periodTo))
                        .amount(finalAmount)
                        .penaltyAmount(penaltyAmount != null ? penaltyAmount : BigDecimal.ZERO)
                        .paymentType(GrbgConstants.PAYMENT_TYPE_MONTHLY)
                        .status(GrbgConstants.BILL_STATUS_GENERATED)
                        .auditDetails(AuditDetails.builder().createdBy(userUuid).createdTime(now).lastModifiedBy(userUuid).lastModifiedTime(now).build())
                        .build();

        garbageRepository.saveBillGenerate(billLog);

        String billNo = "GC-BILL-" + consumerCode + "-" + periodFrom;
        GarbageMonthlyRentPayment monthlyBillRecord = GarbageMonthlyRentPayment.builder()
                .id(UUID.randomUUID().toString())
                .garbageId(garbageApplication.getId())
                .applicationNo(consumerCode)
                .billNo(billNo)
                .demandId(demandId)
                .billDate(billingDate)
                .periodFrom(periodFrom)
                .periodTo(periodTo)
                .billAmount(finalAmount)
                .paymentStatus(GrbgConstants.BILL_STATUS_PENDING)
                .penaltyAmount(penaltyAmount != null ? penaltyAmount : BigDecimal.ZERO)
                .tenant(garbageApplication.getTenantId())
                .auditDetails(AuditDetails.builder().createdBy(userUuid).createdTime(now).lastModifiedBy(userUuid).lastModifiedTime(now).build())
                .build();
        garbageRepository.saveMonthlyBill(monthlyBillRecord);

        // Set billing attributes without overwriting workflow status (APPROVED / RECONNECTED)
        garbageApplication.setDueDate(periodTo);
        garbageApplication.setPaymentStatus(GrbgConstants.STATUS_PENDING_FOR_PAYMENT);
        garbageApplication.setPaymentAmount(finalAmount);
        garbageApplication.setConnectionStatus(GrbgConstants.STATUS_ACTIVE);

        updateDisconnectionHistory(garbageApplication, userUuid, requestInfo);

        if (garbageApplication.getAuditDetails() != null) {
            garbageApplication.getAuditDetails().setLastModifiedBy(userUuid);
            garbageApplication.getAuditDetails().setLastModifiedTime(Instant.now().toEpochMilli());
        } else {
            garbageApplication.setAuditDetails(GrbgUtils.getAuditDetails(userUuid, false));
        }
        GarbageRequest garbageRequest = new GarbageRequest(requestInfo, List.of(garbageApplication));
        garbageRepository.updateGarbageApplication(garbageRequest);
        notificationService.processBillGeneratedNotification(garbageApplication, finalAmount, periodFrom.getMonth().name(), requestInfo);
        log.info("Updated Garbage Application due date to {}, payment status to PENDING_FOR_PAYMENT, payment amount to {} for Application No: {}", periodTo, finalAmount, consumerCode);

        log.info(
                "Demand generated successfully for garbage application {}",
                consumerCode);
        return true;
    }

    /**
     * Updates and archives the disconnection history when a garbage application resumes billing.
     *
     * <p>Checks if active disconnection fields exist in {@code additionalDetail}. If found,
     * appends the disconnection cycle (disconnection date, reason, and reconnection date) into
     * the {@code disconnectionHistory} array, clears the active disconnection attributes, resets
     * the connection status to {@code ACTIVE}, and keeps the updated application state.
     *
     * @param garbageApplication the {@link GarbageApplication} whose disconnection history is being updated
     * @param userUuid       the UUID of the user triggering the update
     * @param requestInfo    the {@link RequestInfo} providing request metadata and user context
     */
    public void updateDisconnectionHistory(GarbageApplication garbageApplication, String userUuid, RequestInfo requestInfo) {
        try {
            if (garbageApplication != null && garbageApplication.getAdditionalDetail() != null && garbageApplication.getAdditionalDetail().isObject()) {
                ObjectNode addDetail = (ObjectNode) garbageApplication.getAdditionalDetail();
                String dDate = addDetail.hasNonNull(GrbgConstants.DISCONNECTION_DATE)
                        ? addDetail.get(GrbgConstants.DISCONNECTION_DATE).asText() : null;
                String dReason = addDetail.hasNonNull(GrbgConstants.DISCONNECTION_REASON)
                        ? addDetail.get(GrbgConstants.DISCONNECTION_REASON).asText() : null;

                if (StringUtils.isNotBlank(dDate)) {
                    ArrayNode history = addDetail.has(GrbgConstants.DISCONNECTION_HISTORY) && addDetail.get(GrbgConstants.DISCONNECTION_HISTORY).isArray()
                            ? (ArrayNode) addDetail.get(GrbgConstants.DISCONNECTION_HISTORY)
                            : addDetail.putArray(GrbgConstants.DISCONNECTION_HISTORY);
                    ObjectNode entry = history.addObject();
                    entry.put(GrbgConstants.DISCONNECTION_DATE, dDate.trim());
                    if (StringUtils.isNotBlank(dReason)) {
                        entry.put(GrbgConstants.DISCONNECTION_REASON, dReason.trim());
                    }
                    entry.put(GrbgConstants.RECONNECTION_DATE, LocalDate.now().toString());

                    addDetail.remove(GrbgConstants.DISCONNECTION_DATE);
                    addDetail.remove(GrbgConstants.DISCONNECTION_REASON);

                    if (garbageApplication.getAuditDetails() != null) {
                        garbageApplication.getAuditDetails().setLastModifiedBy(userUuid);
                        garbageApplication.getAuditDetails().setLastModifiedTime(Instant.now().toEpochMilli());
                    } else {
                        garbageApplication.setAuditDetails(GrbgUtils.getAuditDetails(userUuid, false));
                    }
                    GarbageRequest garbageRequest = new GarbageRequest(requestInfo, List.of(garbageApplication));
                    garbageRepository.updateGarbageApplication(garbageRequest);
                    log.info("Updated disconnection history for Garbage Application: {}", garbageApplication.getApplicationNo());
                }
            }
        } catch (Exception e) {
            log.error("Failed to update disconnection history for Garbage Account {}: {}",
                    garbageApplication != null ? garbageApplication.getApplicationNo() : "null", e.getMessage(), e);
        }
    }

    /**
     * Converts a given {@link LocalDate} to its corresponding epoch timestamp in milliseconds.
     *
     * @param date the date to convert
     * @return the epoch timestamp in milliseconds
     */

    private Long convertToTimestamp(LocalDate date) {
        return date.atStartOfDay().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
    }



}
