package org.egov.garbageservice.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.garbageservice.config.GarbageServiceConfig;
import org.egov.garbageservice.repository.GarbageRepository;
import org.egov.garbageservice.util.GrbgConstants;
import org.egov.tracer.model.CustomException;
import org.egov.garbageservice.web.models.garbage.*;
import org.egov.garbageservice.web.models.user.*;
import org.egov.garbageservice.web.models.workflow.*;
import org.egov.garbageservice.web.models.billing.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Automated billing scheduler running nightly via ShedLock.
 * Halts recurring monthly billing demands for disconnected and permanently disconnected applications
 * as specified in HLD Section 5.3 & 15.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class Scheduler {

    private final GarbageRepository garbageRepository;
    private final DemandService demandService;
    private final UserService userService;
    private final GarbageServiceConfig config;

    /**
     * Nightly job that creates monthly demands for active approved applications.
     * Disconnected and permanently disconnected connections are skipped.
     */
    @Scheduled(cron = "${gc.scheduler.cron:0 0 1 * * ?}")
    @SchedulerLock(name = "GarbageScheduler_generateDemand", lockAtLeastFor = "PT10M", lockAtMostFor = "PT30M")
    public void generateDemands() {
        LocalDate today = LocalDate.now();
        log.info("Starting automated nightly garbage billing scheduler for date: {}", today);
        process(today, RequestInfo.builder().build());
    }

    /**
     * Runs the same billing pass as the nightly job for one date.
     *
     * @param requestInfo caller context
     * @param billingDate billing date, or today when null
     * @return summary of the run
     */
    public String triggerManually(RequestInfo requestInfo, LocalDate billingDate) {
        if (!hasEmployeeRole(requestInfo)) {
            throw new CustomException(GrbgConstants.ERROR_UNAUTHORIZED_CONNECTION_ACTION,
                    "Only a garbage employee can run billing");
        }
        LocalDate date = (billingDate != null ? billingDate : LocalDate.now());
        log.info("Manual scheduler trigger for date: {}", date);
        return process(date, requestInfo);
    }

    private boolean hasEmployeeRole(RequestInfo requestInfo) {
        if (requestInfo == null || requestInfo.getUserInfo() == null || requestInfo.getUserInfo().getRoles() == null
                || config.getEmployeeRoles() == null) {
            return false;
        }
        for (Role role : requestInfo.getUserInfo().getRoles()) {
            if (role == null || role.getCode() == null) {
                continue;
            }
            for (String employeeRole : config.getEmployeeRoles()) {
                if (employeeRole != null && role.getCode().equalsIgnoreCase(employeeRole.trim())) {
                    return true;
                }
            }
        }
        return false;
    }

    private String process(LocalDate billingDate, RequestInfo requestInfo) {
        GarbageSearchCriteria criteria = GarbageSearchCriteria.builder()
                .status(List.of(GrbgConstants.STATUS_APPROVED, GrbgConstants.STATUS_RECONNECTED))
                .connectionStatus(GrbgConstants.STATUS_ACTIVE)
                .isSchedulerCall(true)
                .build();

        List<GarbageApplication> applications = garbageRepository.getGarbageApplications(criteria);

        if (applications.isEmpty()) {
            log.info("No active or approved garbage applications found for billing.");
            return "No garbage applications found with status " + GrbgConstants.STATUS_APPROVED + " and connection_status " + GrbgConstants.STATUS_ACTIVE;
        }

        // Section 2 & 8: Fetch status APPROVED / RECONNECTED and connection_status ACTIVE
        List<GarbageApplication> activeApps = applications.stream()
                .filter(a -> GrbgConstants.STATUS_ACTIVE.equalsIgnoreCase(a.getConnectionStatus()))
                .filter(a -> isBillingDue(a, billingDate))
                .collect(Collectors.toList());

        if (activeApps.isEmpty()) {
            log.info("No garbage applications due for billing on date: {}", billingDate);
            return "No active Garbage Applications due on " + billingDate;
        }

        int generated = 0;

        for (GarbageApplication app : activeApps) {
            try {
                userService.enrichApplicationWithUserDetails(app, criteria, requestInfo);
                if (demandService.generateDemand(requestInfo, app, billingDate)) {
                    generated++;
                    log.info("Demand generated for application: {}", app.getApplicationNo());
                }
            } catch (Exception e) {
                log.error("Failed to generate demand for application {}: {}", app.getApplicationNo(), e.getMessage(), e);
            }
        }

        String result = "Demands generated: " + generated;
        log.info("Billing scheduler execution finished: {}", result);
        return result;
    }

    private boolean isBillingDue(GarbageApplication application, LocalDate schedulerDate) {
        Long approvalTimestamp = application.getApprovalDate();
        if (approvalTimestamp == null) {
            // Default to due on 1st of month if approvalDate is null
            return schedulerDate.getDayOfMonth() == 1;
        }

        LocalDate approvalDate = Instant.ofEpochMilli(approvalTimestamp)
                .atZone(ZoneId.systemDefault())
                .toLocalDate();

        if (schedulerDate.isBefore(approvalDate)) {
            return false;
        }

        int billingDay = Math.min(approvalDate.getDayOfMonth(), schedulerDate.lengthOfMonth());
        return schedulerDate.getDayOfMonth() == billingDay;
    }
}
