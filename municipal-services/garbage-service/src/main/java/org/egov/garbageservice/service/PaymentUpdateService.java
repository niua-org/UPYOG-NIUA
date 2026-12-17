package org.egov.garbageservice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import digit.models.coremodels.BillDetail;
import digit.models.coremodels.PaymentDetail;
import digit.models.coremodels.PaymentRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.garbageservice.config.GarbageServiceConfig;
import org.egov.garbageservice.repository.GarbageRepository;
import org.egov.garbageservice.util.GrbgConstants;
import org.egov.garbageservice.web.models.garbage.*;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * Service processing incoming payment events from Kafka (egov.collection.payment-create).
 * Logs payments to ug_gc_monthly_rent_payment and updates application payment status.
 */
@Service
@Slf4j
public class PaymentUpdateService {

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private GarbageServiceConfig config;

    @Autowired
    private GarbageRepository garbageRepository;

    @Autowired
    private WorkflowService workflowService;

    /**
     * Converts a Kafka payment record and applies it to the matching garbage bill.
     *
     * @param record payment-create message body
     * @param topic source topic
     * @throws JsonProcessingException when the record cannot be read as a payment
     */
    public void process(HashMap<String, Object> record, String topic) throws JsonProcessingException {
        try {
            PaymentRequest paymentRequest = mapper.convertValue(record, PaymentRequest.class);
            process(paymentRequest, topic);
        } catch (Exception e) {
            log.error("Error processing payment update for Garbage: {}", e.getMessage(), e);
            throw new RuntimeException("Error processing payment: " + e.getMessage(), e);
        }
    }

    /**
     * Records a garbage-service collection payment and marks the application paid.
     *
     * @param paymentRequest collection payment
     * @param topic source topic
     */
    public void process(PaymentRequest paymentRequest, String topic) {
        if (paymentRequest == null || paymentRequest.getPayment() == null
                || paymentRequest.getPayment().getPaymentDetails() == null
                || paymentRequest.getPayment().getPaymentDetails().isEmpty()) {
            return;
        }

        String tenantId = paymentRequest.getPayment().getTenantId();
        String userUuid = paymentRequest.getRequestInfo() != null && paymentRequest.getRequestInfo().getUserInfo() != null
                && StringUtils.isNotBlank(paymentRequest.getRequestInfo().getUserInfo().getUuid())
                ? paymentRequest.getRequestInfo().getUserInfo().getUuid()
                : GrbgConstants.USER_TYPE_SYSTEM;
        String paymentMode = paymentRequest.getPayment().getPaymentMode() != null
                ? paymentRequest.getPayment().getPaymentMode().toString()
                : null;
        long now = Instant.now().toEpochMilli();
        LocalDate today = LocalDate.now();

        for (PaymentDetail paymentDetail : paymentRequest.getPayment().getPaymentDetails()) {
            if (paymentDetail == null || !config.getBusinessService().equals(paymentDetail.getBusinessService())) {
                continue;
            }
            if (paymentDetail.getBill() == null || StringUtils.isBlank(paymentDetail.getBill().getConsumerCode())) {
                throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST,
                        "Payment bill or consumerCode missing for businessService: " + paymentDetail.getBusinessService());
            }

            String consumerCode = paymentDetail.getBill().getConsumerCode();
            BigDecimal paidAmount = paymentDetail.getTotalAmountPaid() != null ? paymentDetail.getTotalAmountPaid() : BigDecimal.ZERO;
            BigDecimal totalDue = paymentDetail.getTotalDue() != null ? paymentDetail.getTotalDue() : paidAmount;

            log.info("Processing garbage payment for consumerCode: {}, paidAmount: {}, totalDue: {}", consumerCode, paidAmount, totalDue);

            GarbageSearchCriteria searchCriteria = GarbageSearchCriteria.builder()
                    .tenantId(tenantId)
                    .applicationNumber(Collections.singletonList(consumerCode))
                    .build();

            List<GarbageApplication> applications = garbageRepository.getGarbageApplications(searchCriteria);
            if (applications.isEmpty()) {
                throw new CustomException(GrbgConstants.ERROR_APPLICATION_NOT_FOUND,
                        "No garbage application found for consumerCode: " + consumerCode);
            }

            GarbageApplication app = applications.get(0);
            String appId = app.getId();

            LocalDate periodFrom = today.withDayOfMonth(1);
            LocalDate periodTo = today.plusMonths(1).withDayOfMonth(1).minusDays(1);
            String demandId = null;
            List<BillDetail> billDetails = paymentDetail.getBill().getBillDetails();
            if (billDetails != null && !billDetails.isEmpty()) {
                Long minFrom = null;
                Long maxTo = null;
                for (BillDetail bd : billDetails) {
                    if (bd == null) continue;
                    if (StringUtils.isBlank(demandId) && StringUtils.isNotBlank(bd.getDemandId())) {
                        demandId = bd.getDemandId();
                    }
                    if (bd.getFromPeriod() != null && (minFrom == null || bd.getFromPeriod() < minFrom)) {
                        minFrom = bd.getFromPeriod();
                    }
                    if (bd.getToPeriod() != null && (maxTo == null || bd.getToPeriod() > maxTo)) {
                        maxTo = bd.getToPeriod();
                    }
                }
                if (minFrom != null) {
                    periodFrom = Instant.ofEpochMilli(minFrom).atZone(ZoneId.systemDefault()).toLocalDate();
                }
                if (maxTo != null) {
                    periodTo = Instant.ofEpochMilli(maxTo).atZone(ZoneId.systemDefault()).toLocalDate();
                }
            }

            BigDecimal remainingBalance = totalDue.subtract(paidAmount);
            boolean fullyPaid = remainingBalance.compareTo(BigDecimal.ZERO) <= 0;
            String paymentStatus = fullyPaid ? GrbgConstants.STATUS_PAID : GrbgConstants.STATUS_PENDING_FOR_PAYMENT;
            Long paidDate = paymentDetail.getReceiptDate() != null ? paymentDetail.getReceiptDate() : now;

            GarbageMonthlyRentPayment openBill = findOpenMonthlyBill(consumerCode, tenantId, demandId, periodFrom);
            if (openBill != null) {
                if (openBill.getPeriodFrom() != null) {
                    periodFrom = openBill.getPeriodFrom();
                }
                if (openBill.getPeriodTo() != null) {
                    periodTo = openBill.getPeriodTo();
                }
                if (StringUtils.isBlank(demandId)) {
                    demandId = openBill.getDemandId();
                }
            }
            String billNo = openBill != null && StringUtils.isNotBlank(openBill.getBillNo())
                    ? openBill.getBillNo()
                    : "GC-BILL-" + consumerCode + "-" + periodFrom;
            BigDecimal penaltyAmount = openBill != null && openBill.getPenaltyAmount() != null
                    ? openBill.getPenaltyAmount()
                    : BigDecimal.ZERO;

            GarbageMonthlyRentPayment rentPayment = GarbageMonthlyRentPayment.builder()
                    .id(UUID.randomUUID().toString())
                    .garbageId(appId)
                    .applicationNo(consumerCode)
                    .billNo(billNo)
                    .demandId(demandId)
                    .billDate(today)
                    .periodFrom(periodFrom)
                    .periodTo(periodTo)
                    .billAmount(totalDue)
                    .paymentStatus(paymentStatus)
                    .receiptNo(paymentDetail.getReceiptNumber())
                    .paidAmount(paidAmount)
                    .paidDate(paidDate)
                    .paymentMode(paymentMode)
                    .paidByUuid(userUuid)
                    .penaltyAmount(penaltyAmount)
                    .tenant(tenantId)
                    .auditDetails(AuditDetails.builder().createdBy(userUuid).createdTime(now).lastModifiedBy(userUuid).lastModifiedTime(now).build())
                    .build();

            garbageRepository.saveMonthlyBill(rentPayment);
            log.info("Logged payment to ug_gc_monthly_rent_payment for consumerCode: {}, status: {}", consumerCode, paymentStatus);

            app.setPaymentStatus(paymentStatus);
            app.setPaymentAmount(fullyPaid ? BigDecimal.ZERO : remainingBalance);

            AuditDetails auditDetails = app.getAuditDetails() != null ? app.getAuditDetails() : AuditDetails.builder().build();
            auditDetails.setLastModifiedBy(userUuid);
            auditDetails.setLastModifiedTime(now);
            app.setAuditDetails(auditDetails);

            GarbageRequest garbageRequest = GarbageRequest.builder()
                    .requestInfo(paymentRequest.getRequestInfo())
                    .garbageApplications(Collections.singletonList(app))
                    .build();

            garbageRepository.updateGarbageApplication(garbageRequest);
            log.info("Updated Garbage Application payment status to {} for application: {}", paymentStatus, consumerCode);
        }
    }

    private GarbageMonthlyRentPayment findOpenMonthlyBill(String applicationNo, String tenantId, String demandId, LocalDate periodFrom) {
        List<GarbageMonthlyRentPayment> bills = garbageRepository.getMonthlyPayments(applicationNo, tenantId);
        if (bills == null || bills.isEmpty()) {
            return null;
        }
        if (StringUtils.isNotBlank(demandId)) {
            for (GarbageMonthlyRentPayment bill : bills) {
                if (demandId.equals(bill.getDemandId())) {
                    return bill;
                }
            }
        }
        if (periodFrom != null) {
            for (GarbageMonthlyRentPayment bill : bills) {
                if (periodFrom.equals(bill.getPeriodFrom())) {
                    return bill;
                }
            }
        }
        for (GarbageMonthlyRentPayment bill : bills) {
            if (!GrbgConstants.STATUS_PAID.equalsIgnoreCase(bill.getPaymentStatus())) {
                return bill;
            }
        }
        return null;
    }
}
