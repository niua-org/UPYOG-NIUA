package org.egov.garbageservice.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.response.ResponseInfo;
import org.egov.garbageservice.config.GarbageServiceConfig;
import org.egov.garbageservice.repository.DemandRepository;
import org.egov.garbageservice.repository.GarbageRepository;
import org.egov.garbageservice.service.*;
import org.egov.garbageservice.util.GrbgConstants;
import org.egov.garbageservice.util.ServiceConstants;
import org.egov.garbageservice.util.IdgenUtil;
import org.egov.garbageservice.util.ResponseInfoFactory;
import org.egov.garbageservice.web.models.garbage.*;
import org.egov.garbageservice.web.models.user.*;
import org.egov.garbageservice.web.models.workflow.*;
import org.egov.garbageservice.web.models.billing.*;
import org.egov.garbageservice.web.models.billing.Demand;
import org.egov.garbageservice.web.models.user.User;
import org.egov.garbageservice.service.WorkflowService;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Core implementation of GarbageService implementing multi-application creation,
 * owner-only connection lifecycle guards, and dynamic persona search.
 */
@Service
@Slf4j
public class GarbageServiceImpl implements GarbageService {

    private final GarbageRepository garbageRepository;
    private final UserService userService;
    private final PropertyService propertyService;
    private final NotificationService notificationService;
    private final WorkflowService workflowService;
    private final DemandRepository demandRepository;
    private final DemandService demandService;
    private final IdgenUtil idgenUtil;
    private final ResponseInfoFactory responseInfoFactory;
    private final GarbageServiceConfig config;
    private final GarbageCalculationService calculationService;

    @Autowired
    public GarbageServiceImpl(GarbageRepository garbageRepository, UserService userService,
                              PropertyService propertyService, NotificationService notificationService,
                              WorkflowService workflowService, DemandRepository demandRepository,
                              DemandService demandService,
                              IdgenUtil idgenUtil, ResponseInfoFactory responseInfoFactory,
                              GarbageServiceConfig config, GarbageCalculationService calculationService) {
        this.garbageRepository = garbageRepository;
        this.userService = userService;
        this.propertyService = propertyService;
        this.notificationService = notificationService;
        this.workflowService = workflowService;
        this.demandRepository = demandRepository;
        this.demandService = demandService;
        this.idgenUtil = idgenUtil;
        this.responseInfoFactory = responseInfoFactory;
        this.config = config;
        this.calculationService = calculationService;
    }

    /** {@inheritDoc} */
    @Override
    public GarbageResponse create(GarbageRequest garbageRequest) {
        if (garbageRequest == null || garbageRequest.getRequestInfo() == null) {
            throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST, "RequestInfo cannot be null");
        }
        if (!CollectionUtils.isEmpty(garbageRequest.getGarbageApplications())) {
            garbageRequest.setGarbageApplications(flattenApplications(garbageRequest.getGarbageApplications()));
        }

        normalizeAndAllocateFloors(garbageRequest);
        if (garbageRequest != null) {
            applyTenantOccupiedUnitCount(garbageRequest.getGarbageApplications());
        }

        log.info("Processing create GarbageRequest for applications count: {}",
                garbageRequest != null && garbageRequest.getGarbageApplications() != null ? garbageRequest.getGarbageApplications().size() : 0);

        validateCreateRequest(garbageRequest);
        RequestInfo requestInfo = garbageRequest.getRequestInfo();
        String userUuid = requestInfo.getUserInfo() != null ? requestInfo.getUserInfo().getUuid() : GrbgConstants.USER_TYPE_SYSTEM;
        long now = Instant.now().toEpochMilli();

        String commonOwnerUuid = null;
        String commonPropertyId = null;
        String commonTenantId = null;
        PropertyLocation commonPropertyLocation = null;
        String commonParentApplicationNo = null;

        for (GarbageApplication app : garbageRequest.getGarbageApplications()) {
            if (StringUtils.isBlank(app.getId())) {
                app.setId(UUID.randomUUID().toString());
            }

            if (StringUtils.isBlank(app.getApplicationNo())) {
                app.setApplicationNo(idgenUtil.generateApplicationNumber(requestInfo, app.getTenantId()));
            }
            if (StringUtils.isBlank(app.getGarbageNo())) {
                app.setGarbageNo(idgenUtil.generateGarbageNumber(requestInfo, app.getTenantId()));
            }

            // Audit details
            AuditDetails auditDetails = AuditDetails.builder()
                    .createdBy(userUuid)
                    .createdTime(now)
                    .lastModifiedBy(userUuid)
                    .lastModifiedTime(now)
                    .build();
            app.setAuditDetails(auditDetails);

            // User Resolution & Creation (referencing tp-services pattern)
            ApplicantDetail primaryApplicant = !CollectionUtils.isEmpty(app.getApplicantDetails())
                    ? app.getApplicantDetails().get(0)
                    : null;

            boolean isOwnerApp = Boolean.TRUE.equals(app.getIsOwner());
            if (isOwnerApp && commonParentApplicationNo == null) {
                commonParentApplicationNo = app.getApplicationNo();
            } else if (!isOwnerApp) {
                String ownerApplicationNo = commonParentApplicationNo;
                if (ownerApplicationNo == null && StringUtils.isNotBlank(app.getPropertyId())) {
                    GarbageSearchCriteria ownerCriteria = GarbageSearchCriteria.builder()
                            .tenantId(app.getTenantId())
                            .propertyId(Collections.singletonList(app.getPropertyId()))
                            .isSchedulerCall(true)
                            .build();
                    List<GarbageApplication> propertyApps = garbageRepository.getGarbageApplications(ownerCriteria);
                    GarbageApplication existingOwnerApp = CollectionUtils.isEmpty(propertyApps) ? null : propertyApps.stream()
                            .filter(existing -> Boolean.TRUE.equals(existing.getIsOwner()))
                            .filter(existing -> !GrbgConstants.STATUS_REJECTED.equalsIgnoreCase(existing.getStatus()))
                            .filter(existing -> !GrbgConstants.STATUS_PERMANENTLY_DISCONNECTED.equalsIgnoreCase(existing.getConnectionStatus()))
                            .findFirst()
                            .orElse(null);
                    if (existingOwnerApp == null) {
                        throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST,
                                "Owner garbage application is required before creating a tenant application for Property: " + app.getPropertyId());
                    }
                    ownerApplicationNo = existingOwnerApp.getApplicationNo();
                    if (StringUtils.isBlank(app.getOwnerUuid())) {
                        app.setOwnerUuid(existingOwnerApp.getOwnerUuid());
                    }
                    if (commonOwnerUuid == null) {
                        commonOwnerUuid = existingOwnerApp.getOwnerUuid();
                    }
                    if (commonPropertyId == null) {
                        commonPropertyId = existingOwnerApp.getPropertyId();
                    }
                    if (commonTenantId == null) {
                        commonTenantId = existingOwnerApp.getTenantId();
                    }
                    if (commonPropertyLocation == null) {
                        commonPropertyLocation = existingOwnerApp.getPropertyLocation();
                    }
                }
                if (ownerApplicationNo == null) {
                    throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST,
                            "Owner garbage application is required before creating a tenant application for Property: " + app.getPropertyId());
                }
                if (StringUtils.isNotBlank(app.getParentApplicationNo())
                        && !ownerApplicationNo.equalsIgnoreCase(app.getParentApplicationNo())) {
                    throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST,
                            "parentApplicationNo does not match the owner application for Property: " + app.getPropertyId());
                }
                app.setParentApplicationNo(ownerApplicationNo);
            }

            if (isOwnerApp) {
                commonPropertyId = app.getPropertyId();
                commonTenantId = app.getTenantId();
                commonPropertyLocation = app.getPropertyLocation();

                if (primaryApplicant != null && StringUtils.isNotBlank(primaryApplicant.getMobileNumber())) {
                    User ownerUser = userService.fetchExistingUser(app.getTenantId(), primaryApplicant, requestInfo);
                    if (ownerUser != null && StringUtils.isNotBlank(ownerUser.getUuid())) {
                        app.setOwnerUuid(ownerUser.getUuid());
                        commonOwnerUuid = ownerUser.getUuid();
                    }
                }
                if (commonOwnerUuid == null && StringUtils.isNotBlank(app.getOwnerUuid())) {
                    commonOwnerUuid = app.getOwnerUuid();
                }
                if (StringUtils.isBlank(app.getOwnerUuid())) {
                    throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST,
                            "Owner mobile number or ownerUuid is required for owner garbage application");
                }
            } else {
                // Tenant Application: inherit property context from owner application if missing
                if (StringUtils.isBlank(app.getPropertyId()) && commonPropertyId != null) {
                    app.setPropertyId(commonPropertyId);
                }
                if (StringUtils.isBlank(app.getTenantId()) && commonTenantId != null) {
                    app.setTenantId(commonTenantId);
                }
                if (app.getPropertyLocation() == null && commonPropertyLocation != null) {
                    app.setPropertyLocation(commonPropertyLocation);
                }
                if (app.getGarbageSpecification() != null && StringUtils.isBlank(app.getGarbageSpecification().getPropertyType())) {
                    app.getGarbageSpecification().setPropertyType(GrbgConstants.PROPERTY_TYPE_TENANT);
                }

                if (primaryApplicant != null && StringUtils.isNotBlank(primaryApplicant.getMobileNumber())) {
                    User tenantUser = userService.fetchExistingUser(app.getTenantId(), primaryApplicant, requestInfo);
                    if (tenantUser == null) {
                        if (!Boolean.FALSE.equals(primaryApplicant.getCreateUser())) {
                            tenantUser = userService.createUserHandler(requestInfo, primaryApplicant, app.getTenantId());
                        }
                    } else if (Boolean.TRUE.equals(primaryApplicant.getUpdateUser())) {
                        assertCallerCanUpdateUser(requestInfo, tenantUser);
                        tenantUser = userService.updateUserHandler(requestInfo, tenantUser, primaryApplicant, app.getTenantId());
                    }
                    if (tenantUser != null) {
                        app.setTenantUuid(tenantUser.getUuid());
                    }
                }
                if (StringUtils.isBlank(app.getOwnerUuid()) && commonOwnerUuid != null) {
                    app.setOwnerUuid(commonOwnerUuid);
                }
            }

            // Dynamically enrich property address details
            propertyService.enrichApplicationWithPropertyDetails(app, requestInfo);

            // Enrich Specification
            if (app.getGarbageSpecification() != null) {
                GarbageSpecification spec = app.getGarbageSpecification();
                if (StringUtils.isBlank(spec.getId())) {
                    spec.setId(UUID.randomUUID().toString());
                }
                spec.setGarbageId(app.getId());
                spec.setAuditDetails(auditDetails);
            }

            // Enrich Documents
            if (!CollectionUtils.isEmpty(app.getDocuments())) {
                for (GarbageDocument doc : app.getDocuments()) {
                    doc.setDocumentDetailId(UUID.randomUUID().toString());
                    doc.setGarbageId(app.getId());
                    doc.setAuditDetails(auditDetails);
                }
            }

            // Default status & workflow transition
            if (StringUtils.isBlank(app.getStatus())) {
                app.setStatus(GrbgConstants.STATUS_APPLICATION_CREATED);
            }
            if (app.getWorkflow() == null) {
                app.setWorkflow(WorkflowRequest.builder().action(GrbgConstants.ACTION_APPLY).build());
            }
            app.setConnectionStatus(GrbgConstants.SERVICE_STATUS_IN_WORKFLOW);
            workflowService.updateWorkflowStatus(requestInfo, app);
            if (GrbgConstants.STATUS_APPROVED.equalsIgnoreCase(app.getStatus())) {
                app.setConnectionStatus(GrbgConstants.STATUS_ACTIVE);
                if (app.getApprovalDate() == null) {
                    app.setApprovalDate(now);
                }
            }
        }

        // Clear nested child lists now that children live in the top-level flattened list
        for (GarbageApplication app : garbageRequest.getGarbageApplications()) {
            app.setChildGarbageApplications(new ArrayList<>());
        }

        // Persist to Kafka
        garbageRepository.saveGarbageApplication(garbageRequest);

        for (GarbageApplication app : garbageRequest.getGarbageApplications()) {
            if (GrbgConstants.STATUS_APPROVED.equalsIgnoreCase(app.getStatus())) {
                userService.enrichApplicationWithUserDetails(app, null, requestInfo);
                generateInitialDemandOnApproval(requestInfo, app);
            }
        }

        // Transactional SMS Notifications
        notificationService.processApplyNotification(garbageRequest);

        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, true);
        return GarbageResponse.of(responseInfo, garbageRequest.getGarbageApplications());
    }

    /** {@inheritDoc} */
    @Override
    public GarbageResponse update(GarbageRequest garbageRequest) {
        log.info("Processing update GarbageRequest for applications count: {}",
                garbageRequest.getGarbageApplications() != null ? garbageRequest.getGarbageApplications().size() : 0);

        validateUpdateRequest(garbageRequest);
        RequestInfo requestInfo = garbageRequest.getRequestInfo();
        String userUuid = requestInfo.getUserInfo() != null ? requestInfo.getUserInfo().getUuid() : GrbgConstants.USER_TYPE_SYSTEM;
        long now = Instant.now().toEpochMilli();

        List<GarbageApplication> newlyApprovedApps = new ArrayList<>();

        for (GarbageApplication app : garbageRequest.getGarbageApplications()) {
            GarbageSearchCriteria searchCriteria = GarbageSearchCriteria.builder()
                    .tenantId(app.getTenantId())
                    .applicationNumber(Collections.singletonList(app.getApplicationNo()))
                    .build();

            List<GarbageApplication> existingApps = garbageRepository.getGarbageApplications(searchCriteria);
            if (CollectionUtils.isEmpty(existingApps)) {
                throw new CustomException(GrbgConstants.ERROR_APPLICATION_NOT_FOUND, "No application found with applicationNo: " + app.getApplicationNo());
            }

            GarbageApplication existingApp = existingApps.get(0);

            ApplicantDetail primaryApplicant = CollectionUtils.isEmpty(app.getApplicantDetails())
                    ? null
                    : app.getApplicantDetails().get(0);
            if (!Boolean.TRUE.equals(existingApp.getIsOwner())
                    && primaryApplicant != null
                    && Boolean.TRUE.equals(primaryApplicant.getUpdateUser())
                    && StringUtils.isNotBlank(primaryApplicant.getMobileNumber())) {
                String userTenantId = StringUtils.isNotBlank(app.getTenantId()) ? app.getTenantId() : existingApp.getTenantId();
                User existingOwner = userService.fetchExistingUser(userTenantId, primaryApplicant, requestInfo);
                if (existingOwner != null) {
                    assertLinkedApplicationUser(existingApp, existingOwner);
                    assertCallerCanUpdateUser(requestInfo, existingOwner);
                    userService.updateUserHandler(requestInfo, existingOwner, primaryApplicant, userTenantId);
                }
            }
            // Owner update payload nests tenants; honour updateUser on those children too.
            if (!CollectionUtils.isEmpty(app.getChildGarbageApplications())) {
                for (GarbageApplication child : app.getChildGarbageApplications()) {
                    ApplicantDetail childApplicant = CollectionUtils.isEmpty(child.getApplicantDetails())
                            ? null
                            : child.getApplicantDetails().get(0);
                    if (childApplicant == null
                            || !Boolean.TRUE.equals(childApplicant.getUpdateUser())
                            || StringUtils.isBlank(childApplicant.getMobileNumber())) {
                        continue;
                    }
                    String childTenantId = StringUtils.isNotBlank(child.getTenantId()) ? child.getTenantId() : app.getTenantId();
                    GarbageSearchCriteria childCriteria = GarbageSearchCriteria.builder()
                            .tenantId(childTenantId)
                            .applicationNumber(Collections.singletonList(child.getApplicationNo()))
                            .build();
                    List<GarbageApplication> existingChildren = garbageRepository.getGarbageApplications(childCriteria);
                    if (CollectionUtils.isEmpty(existingChildren)) {
                        continue;
                    }
                    GarbageApplication existingChild = existingChildren.get(0);
                    User existingTenantUser = userService.fetchExistingUser(childTenantId, childApplicant, requestInfo);
                    if (existingTenantUser != null) {
                        assertLinkedApplicationUser(existingChild, existingTenantUser);
                        assertCallerCanUpdateUser(requestInfo, existingTenantUser);
                        userService.updateUserHandler(requestInfo, existingTenantUser, childApplicant, childTenantId);
                    }
                }
            }

            // Guard against modifying permanently disconnected applications
            if (GrbgConstants.STATUS_PERMANENTLY_DISCONNECTED.equalsIgnoreCase(existingApp.getStatus())
                    || GrbgConstants.STATUS_PERMANENTLY_DISCONNECTED.equalsIgnoreCase(existingApp.getConnectionStatus())) {
                throw new CustomException(GrbgConstants.ERROR_APPLICATION_TERMINATED, "Cannot modify permanently disconnected garbage application: " + existingApp.getApplicationNo());
            }

            String action = app.getWorkflow() != null ? app.getWorkflow().getAction() : null;
            mergePreservedApplicationFields(app, existingApp, action, userUuid, now);

            if (GrbgConstants.ACTION_DISCONNECT.equalsIgnoreCase(action)) {
                validateLifecycleInitiation(existingApp, GrbgConstants.ACTION_DISCONNECT, requestInfo);
                initiateLifecycleWorkflow(app, existingApp, GrbgConstants.BUSINESS_SERVICE_DISCONNECTION,
                        GrbgConstants.REQUEST_TYPE_DISCONNECTION, GrbgConstants.REASON_TEMPORARY_DISCONNECTION,
                        requestInfo, userUuid, now);
                log.info("Initiated DISCONNECT workflow for applicationNo: {}", existingApp.getApplicationNo());

            } else if (GrbgConstants.ACTION_RECONNECT.equalsIgnoreCase(action)) {
                validateLifecycleInitiation(existingApp, GrbgConstants.ACTION_RECONNECT, requestInfo);
                initiateLifecycleWorkflow(app, existingApp, GrbgConstants.BUSINESS_SERVICE_RECONNECTION,
                        GrbgConstants.REQUEST_TYPE_RECONNECTION, GrbgConstants.REASON_SERVICE_RECONNECTION,
                        requestInfo, userUuid, now);
                log.info("Initiated RECONNECT workflow for applicationNo: {}", existingApp.getApplicationNo());

            } else if (GrbgConstants.ACTION_PERMANENT_DISCONNECT.equalsIgnoreCase(action)) {
                validateLifecycleInitiation(existingApp, GrbgConstants.ACTION_PERMANENT_DISCONNECT, requestInfo);
                initiateLifecycleWorkflow(app, existingApp, GrbgConstants.BUSINESS_SERVICE_DISCONNECTION,
                        GrbgConstants.REQUEST_TYPE_PERMANENT_DISCONNECTION, GrbgConstants.REASON_PERMANENT_DISCONNECTION,
                        requestInfo, userUuid, now);
                log.info("Initiated PERMANENT_DISCONNECT workflow for applicationNo: {}", existingApp.getApplicationNo());

            } else if (app.getWorkflow() != null && StringUtils.isNotBlank(action)) {
                GarbageConnectionLog activeLog = findInitiatedConnectionLog(existingApp);
                String workflowBusinessId = existingApp.getApplicationNo();

                if (activeLog != null) {
                    String lifecycleBs = GrbgConstants.REQUEST_TYPE_RECONNECTION.equalsIgnoreCase(activeLog.getRequestType())
                            ? GrbgConstants.BUSINESS_SERVICE_RECONNECTION
                            : GrbgConstants.BUSINESS_SERVICE_DISCONNECTION;
                    app.setBusinessService(lifecycleBs);
                    workflowBusinessId = activeLog.getRequestNo();
                } else {
                    app.setBusinessService(existingApp.getBusinessService());
                }

                workflowService.updateWorkflowStatus(requestInfo, app, workflowBusinessId);
                handleWorkflowTransitionResult(app, existingApp, activeLog, requestInfo, userUuid, now, newlyApprovedApps);
            }
        }

        for (GarbageApplication approvedApp : newlyApprovedApps) {
            generateInitialDemandOnApproval(requestInfo, approvedApp);
        }
        garbageRepository.updateGarbageApplication(garbageRequest);
        for (GarbageApplication updatedApp : garbageRequest.getGarbageApplications()) {
            userService.enrichApplicationWithUserDetails(updatedApp, null, requestInfo);
            propertyService.enrichApplicationWithPropertyDetails(updatedApp, requestInfo);
        }
        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, true);
        return GarbageResponse.of(responseInfo, garbageRequest.getGarbageApplications());
    }

    private void mergePreservedApplicationFields(GarbageApplication app, GarbageApplication existingApp,
                                                 String action, String userUuid, long now) {
        boolean isEditAction = GrbgConstants.ACTION_EDIT.equalsIgnoreCase(action);

        app.setId(existingApp.getId());
        app.setApplicationNo(existingApp.getApplicationNo());
        app.setParentApplicationNo(existingApp.getParentApplicationNo());
        app.setGarbageNo(existingApp.getGarbageNo());
        app.setOwnerUuid(existingApp.getOwnerUuid());
        app.setTenantUuid(existingApp.getTenantUuid());
        app.setApprovalDate(existingApp.getApprovalDate());
        app.setStatus(existingApp.getStatus());
        app.setConnectionStatus(existingApp.getConnectionStatus());
        app.setBusinessService(existingApp.getBusinessService());
        app.setArrears(existingApp.getArrears());
        app.setPaymentStatus(existingApp.getPaymentStatus());
        app.setPaymentAmount(existingApp.getPaymentAmount());
        app.setDueDate(existingApp.getDueDate());
        if (StringUtils.isBlank(app.getTenantId())) {
            app.setTenantId(existingApp.getTenantId());
        }
        if (StringUtils.isBlank(app.getPropertyId())) {
            app.setPropertyId(existingApp.getPropertyId());
        }
        if (StringUtils.isBlank(app.getChannel())) {
            app.setChannel(existingApp.getChannel());
        }
        if (!isEditAction || StringUtils.isBlank(app.getOldGarbageNo())) {
            app.setOldGarbageNo(existingApp.getOldGarbageNo());
        }
        if (app.getAdditionalDetail() == null) {
            app.setAdditionalDetail(existingApp.getAdditionalDetail());
        }
        if (app.getPropertyLocation() == null) {
            app.setPropertyLocation(existingApp.getPropertyLocation());
        }

        AuditDetails appAudit = existingApp.getAuditDetails() != null ? existingApp.getAuditDetails() : AuditDetails.builder().build();
        appAudit.setLastModifiedBy(userUuid);
        appAudit.setLastModifiedTime(now);
        app.setAuditDetails(appAudit);

        if (isEditAction && app.getGarbageSpecification() != null) {
            GarbageSpecification spec = app.getGarbageSpecification();
            GarbageSpecification existingSpec = existingApp.getGarbageSpecification();
            spec.setId(existingSpec != null && StringUtils.isNotBlank(existingSpec.getId())
                    ? existingSpec.getId()
                    : UUID.randomUUID().toString());
            spec.setGarbageId(existingApp.getId());
            if (existingSpec != null && StringUtils.isBlank(spec.getPropertyType())) {
                spec.setPropertyType(existingSpec.getPropertyType());
            }
            String resolvedFloor = StringUtils.isNotBlank(app.getFloorNo()) ? app.getFloorNo() : spec.getFloorNo();
            if (GrbgConstants.FLOOR_NONE.equalsIgnoreCase(resolvedFloor) || GrbgConstants.FLOOR_NULL.equalsIgnoreCase(resolvedFloor)) {
                resolvedFloor = null;
            }
            app.setFloorNo(resolvedFloor);
            spec.setFloorNo(resolvedFloor);
            applyTenantOccupiedUnitCount(Collections.singletonList(app));
            AuditDetails specAudit = existingSpec != null && existingSpec.getAuditDetails() != null
                    ? existingSpec.getAuditDetails()
                    : AuditDetails.builder().createdBy(appAudit.getCreatedBy()).createdTime(appAudit.getCreatedTime()).build();
            specAudit.setLastModifiedBy(userUuid);
            specAudit.setLastModifiedTime(now);
            spec.setAuditDetails(specAudit);
        } else {
            app.setFloorNo(existingApp.getFloorNo());
            app.setGarbageSpecification(existingApp.getGarbageSpecification());
            if (app.getGarbageSpecification() != null && app.getGarbageSpecification().getAuditDetails() == null) {
                app.getGarbageSpecification().setAuditDetails(appAudit);
            }
        }

        if (isEditAction || !CollectionUtils.isEmpty(app.getDocuments())) {
            List<GarbageDocument> incomingDocs = app.getDocuments() != null ? app.getDocuments() : Collections.emptyList();
            List<GarbageDocument> existingDocs = existingApp.getDocuments() != null ? existingApp.getDocuments() : Collections.emptyList();
            for (GarbageDocument doc : incomingDocs) {
                if (doc == null) continue;
                GarbageDocument matchedExisting = null;
                if (StringUtils.isNotBlank(doc.getDocumentDetailId())) {
                    matchedExisting = existingDocs.stream()
                            .filter(d -> doc.getDocumentDetailId().equals(d.getDocumentDetailId()))
                            .findFirst().orElse(null);
                }
                if (matchedExisting == null && StringUtils.isNotBlank(doc.getDocumentType())) {
                    String prefix = doc.getDocumentType().split("\\.")[0];
                    matchedExisting = existingDocs.stream()
                            .filter(d -> doc.getDocumentType().equals(d.getDocumentType()))
                            .findFirst()
                            .orElseGet(() -> existingDocs.stream()
                                    .filter(d -> StringUtils.isNotBlank(d.getDocumentType())
                                            && prefix.equals(d.getDocumentType().split("\\.")[0]))
                                    .findFirst().orElse(null));
                }
                if (StringUtils.isBlank(doc.getDocumentDetailId())) {
                    doc.setDocumentDetailId(matchedExisting != null && StringUtils.isNotBlank(matchedExisting.getDocumentDetailId())
                            ? matchedExisting.getDocumentDetailId()
                            : UUID.randomUUID().toString());
                }
                doc.setGarbageId(existingApp.getId());
                AuditDetails existingDocAudit = matchedExisting != null ? matchedExisting.getAuditDetails() : null;
                AuditDetails docAudit = doc.getAuditDetails() != null
                        ? doc.getAuditDetails()
                        : (existingDocAudit != null
                                ? existingDocAudit
                                : AuditDetails.builder().createdBy(userUuid).createdTime(now).build());
                docAudit.setLastModifiedBy(userUuid);
                docAudit.setLastModifiedTime(now);
                doc.setAuditDetails(docAudit);
            }
        } else {
            app.setDocuments(existingApp.getDocuments());
        }
    }

    private GarbageConnectionLog findInitiatedConnectionLog(GarbageApplication existingApp) {
        if (existingApp == null || CollectionUtils.isEmpty(existingApp.getConnectionLogs())) {
            return null;
        }
        return existingApp.getConnectionLogs().stream()
                .filter(logEntry -> GrbgConstants.LOG_STATUS_INITIATED.equalsIgnoreCase(logEntry.getStatus()))
                .max(Comparator.comparingLong(logEntry -> logEntry.getAuditDetails() != null && logEntry.getAuditDetails().getCreatedTime() != null
                        ? logEntry.getAuditDetails().getCreatedTime() : 0L))
                .orElse(null);
    }

    private void validateLifecycleInitiation(GarbageApplication existingApp, String action, RequestInfo requestInfo) {
        validateOwnerAuthorization(existingApp, requestInfo);

        GarbageConnectionLog pendingLog = findInitiatedConnectionLog(existingApp);
        if (pendingLog != null) {
            throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST,
                    "A connection lifecycle request (" + pendingLog.getRequestNo() + ") is already in progress for application: "
                            + existingApp.getApplicationNo());
        }

        String appStatus = existingApp.getStatus();
        String connStatus = existingApp.getConnectionStatus();

        if (GrbgConstants.ACTION_DISCONNECT.equalsIgnoreCase(action)) {
            boolean isEligibleStatus = GrbgConstants.STATUS_APPROVED.equalsIgnoreCase(appStatus)
                    || GrbgConstants.STATUS_RECONNECTED.equalsIgnoreCase(appStatus)
                    || GrbgConstants.STATUS_ACTIVE.equalsIgnoreCase(appStatus);
            if (!isEligibleStatus || !GrbgConstants.STATUS_ACTIVE.equalsIgnoreCase(connStatus)) {
                throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST,
                        "Garbage connection must be APPROVED and ACTIVE to apply for disconnection. Current status: "
                                + appStatus + ", connectionStatus: " + connStatus);
            }
            validateArrearsCleared(existingApp, requestInfo, action);
        } else if (GrbgConstants.ACTION_PERMANENT_DISCONNECT.equalsIgnoreCase(action)) {
            boolean isEligibleStatus = GrbgConstants.STATUS_APPROVED.equalsIgnoreCase(appStatus)
                    || GrbgConstants.STATUS_RECONNECTED.equalsIgnoreCase(appStatus)
                    || GrbgConstants.STATUS_ACTIVE.equalsIgnoreCase(appStatus)
                    || GrbgConstants.STATUS_DISCONNECTED.equalsIgnoreCase(appStatus);
            boolean isEligibleConn = GrbgConstants.STATUS_ACTIVE.equalsIgnoreCase(connStatus)
                    || GrbgConstants.STATUS_DISCONNECTED.equalsIgnoreCase(connStatus);
            if (!isEligibleStatus || !isEligibleConn) {
                throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST,
                        "Garbage connection must be ACTIVE or temporarily DISCONNECTED for permanent disconnection. Current status: "
                                + appStatus + ", connectionStatus: " + connStatus);
            }
            validateArrearsCleared(existingApp, requestInfo, action);
        } else if (GrbgConstants.ACTION_RECONNECT.equalsIgnoreCase(action)) {
            if (!GrbgConstants.STATUS_DISCONNECTED.equalsIgnoreCase(connStatus)
                    && !GrbgConstants.STATUS_DISCONNECTED.equalsIgnoreCase(appStatus)) {
                throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST,
                        "Garbage connection must be temporarily DISCONNECTED to apply for reconnection. Current connectionStatus: " + connStatus);
            }
            validateArrearsCleared(existingApp, requestInfo, action);
        }
    }

    private void initiateLifecycleWorkflow(GarbageApplication app, GarbageApplication existingApp,
                                           String businessService, String requestType, String defaultReason,
                                           RequestInfo requestInfo, String userUuid, long now) {
        String requestNo = idgenUtil.generateRequestNumber(requestInfo, existingApp.getTenantId(), requestType);
        app.setBusinessService(businessService);

        workflowService.updateWorkflowStatus(requestInfo, app, requestNo);

        // Preserve existing connectionStatus until approver completes the workflow
        app.setConnectionStatus(existingApp.getConnectionStatus());

        String requestedReason = (app.getConnectionLog() != null && StringUtils.isNotBlank(app.getConnectionLog().getReason()))
                ? app.getConnectionLog().getReason()
                : (app.getWorkflow() != null && StringUtils.isNotBlank(app.getWorkflow().getComments())
                ? app.getWorkflow().getComments() : defaultReason);
        String reasonDetails = (app.getConnectionLog() != null && StringUtils.isNotBlank(app.getConnectionLog().getReasonDetails()))
                ? app.getConnectionLog().getReasonDetails()
                : (app.getWorkflow() != null ? app.getWorkflow().getComments() : null);
        LocalDate effectiveFrom = (app.getConnectionLog() != null && app.getConnectionLog().getEffectiveFrom() != null)
                ? app.getConnectionLog().getEffectiveFrom()
                : LocalDate.now();

        GarbageConnectionLog connLog = GarbageConnectionLog.builder()
                .id(UUID.randomUUID().toString())
                .garbageId(existingApp.getId())
                .applicationNo(existingApp.getApplicationNo())
                .requestNo(requestNo)
                .requestType(requestType)
                .propertyId(existingApp.getPropertyId())
                .workflowStatus(app.getStatus())
                .requestedByUuid(userUuid)
                .status(GrbgConstants.LOG_STATUS_INITIATED)
                .reason(requestedReason)
                .reasonDetails(reasonDetails)
                .effectiveFrom(effectiveFrom)
                .feeCharged(BigDecimal.ZERO)
                .auditDetails(AuditDetails.builder().createdBy(userUuid).createdTime(now).lastModifiedBy(userUuid).lastModifiedTime(now).build())
                .build();

        garbageRepository.saveConnectionLog(connLog);
        List<GarbageConnectionLog> updatedLogs = new ArrayList<>(
                CollectionUtils.isEmpty(existingApp.getConnectionLogs()) ? Collections.emptyList() : existingApp.getConnectionLogs());
        updatedLogs.add(0, connLog);
        app.setConnectionLogs(updatedLogs);
    }

    private void generateInitialDemandOnApproval(RequestInfo requestInfo, GarbageApplication app) {
        boolean generated = demandService.generateDemand(requestInfo, app, LocalDate.now());
        log.info("Initial demand generation on approval for {}: {}", app.getApplicationNo(), generated);
    }

    private void handleWorkflowTransitionResult(GarbageApplication app, GarbageApplication existingApp,
                                                GarbageConnectionLog activeLog, RequestInfo requestInfo,
                                                String userUuid, long now,
                                                List<GarbageApplication> newlyApprovedApps) {
        String newStatus = app.getStatus();
        String comments = app.getWorkflow() != null ? app.getWorkflow().getComments() : null;

        if (activeLog == null) {
            boolean approved = GrbgConstants.STATUS_APPROVED.equalsIgnoreCase(newStatus)
                    || GrbgConstants.STATUS_ACTIVE.equalsIgnoreCase(newStatus);
            if (approved) {
                app.setConnectionStatus(GrbgConstants.STATUS_ACTIVE);
                if (app.getApprovalDate() == null) {
                    app.setApprovalDate(now);
                }
                userService.enrichApplicationWithUserDetails(app, null, requestInfo);
                notificationService.processApprovalNotification(app, requestInfo);
                newlyApprovedApps.add(app);
            } else if (GrbgConstants.STATUS_REJECTED.equalsIgnoreCase(newStatus)) {
                app.setConnectionStatus(GrbgConstants.SERVICE_STATUS_INACTIVE);
            }
            return;
        }

        if (activeLog != null) {
            AuditDetails logAudit = activeLog.getAuditDetails() != null ? activeLog.getAuditDetails() : AuditDetails.builder().build();
            logAudit.setLastModifiedBy(userUuid);
            logAudit.setLastModifiedTime(now);
            activeLog.setAuditDetails(logAudit);
            activeLog.setWorkflowStatus(newStatus);

            if (GrbgConstants.STATUS_DISCONNECTED.equalsIgnoreCase(newStatus)
                    || GrbgConstants.STATUS_PERMANENTLY_DISCONNECTED.equalsIgnoreCase(newStatus)) {
                app.setConnectionStatus(newStatus);
                activeLog.setStatus(GrbgConstants.STATUS_APPROVED);
                activeLog.setApprovedByUuid(userUuid);
                activeLog.setApprovedTime(now);
                userService.enrichApplicationWithUserDetails(existingApp, null, requestInfo);
                notificationService.processDisconnectNotification(existingApp, LocalDate.now(), requestInfo);
            } else if (GrbgConstants.STATUS_RECONNECTED.equalsIgnoreCase(newStatus)
                    || GrbgConstants.STATUS_APPROVED.equalsIgnoreCase(newStatus)
                    || GrbgConstants.STATUS_ACTIVE.equalsIgnoreCase(newStatus)) {
                app.setConnectionStatus(GrbgConstants.STATUS_ACTIVE);
                app.setStatus(GrbgConstants.STATUS_APPROVED);
                app.setBusinessService(GrbgConstants.BUSINESS_SERVICE_GARBAGE);
                activeLog.setStatus(GrbgConstants.STATUS_APPROVED);
                activeLog.setApprovedByUuid(userUuid);
                activeLog.setApprovedTime(now);
                userService.enrichApplicationWithUserDetails(existingApp, null, requestInfo);
                notificationService.processReconnectNotification(existingApp, requestInfo);
            } else if (GrbgConstants.STATUS_REJECTED.equalsIgnoreCase(newStatus)) {
                activeLog.setStatus(GrbgConstants.STATUS_REJECTED);
                activeLog.setRejectionReason(comments);
                activeLog.setApprovedByUuid(userUuid);
                activeLog.setApprovedTime(now);
                // Restore parent application's operational status & businessService when lifecycle request is rejected
                String prevConnStatus = existingApp.getConnectionStatus();
                app.setConnectionStatus(prevConnStatus);
                app.setBusinessService(GrbgConstants.BUSINESS_SERVICE_GARBAGE);
                app.setStatus(GrbgConstants.STATUS_DISCONNECTED.equalsIgnoreCase(prevConnStatus)
                        ? GrbgConstants.STATUS_DISCONNECTED
                        : GrbgConstants.STATUS_APPROVED);
            }

            garbageRepository.updateConnectionLog(activeLog);
            app.setConnectionLogs(existingApp.getConnectionLogs());
        }
    }

    /** {@inheritDoc} */
    @Override
    public GarbageResponse search(GarbageSearchCriteria criteria, RequestInfo requestInfo) {
        log.info("Searching garbage applications");
        requireCaller(requestInfo, "User context is required to search garbage applications");

        if (criteria == null) {
            criteria = new GarbageSearchCriteria();
        }
        criteria.setIsSchedulerCall(false);

        // Persona Search Routing (HLD Section 17 & 18)
        String resolvedOwnerType = criteria.getResolvedOwnerType();
        List<String> userUuids = Collections.emptyList();

        boolean hasDirectIdentifier = !CollectionUtils.isEmpty(criteria.getResolvedApplicationNumbers())
                || !CollectionUtils.isEmpty(criteria.getResolvedGarbageNumbers())
                || !CollectionUtils.isEmpty(criteria.getResolvedPropertyIds());

        if (!hasDirectIdentifier) {
            boolean needsUserResolution = false;
            String mobileToSearch = StringUtils.isNotBlank(criteria.getMobileNumber())
                    ? criteria.getMobileNumber()
                    : (requestInfo != null && requestInfo.getUserInfo() != null ? requestInfo.getUserInfo().getMobileNumber() : null);

            if (StringUtils.isNotBlank(criteria.getMobileNumber())) {
                needsUserResolution = true;
                userUuids = userService.searchUserUuidsByMobile(criteria.getTenantId(), criteria.getMobileNumber(), requestInfo);
            } else if (CollectionUtils.isEmpty(criteria.getOwnerUuids()) && CollectionUtils.isEmpty(criteria.getTenantUuids())
                    && StringUtils.isBlank(criteria.getOwnerUuid()) && StringUtils.isBlank(criteria.getTenantUuid())) {
                if (requestInfo != null && requestInfo.getUserInfo() != null
                        && GrbgConstants.USER_TYPE_CITIZEN.equalsIgnoreCase(requestInfo.getUserInfo().getType())) {
                    needsUserResolution = true;
                    if (StringUtils.isNotBlank(mobileToSearch)) {
                        userUuids = userService.searchUserUuidsByMobile(criteria.getTenantId(), mobileToSearch, requestInfo);
                    }
                    if (userUuids.isEmpty() && StringUtils.isNotBlank(requestInfo.getUserInfo().getUuid())) {
                        userUuids = Collections.singletonList(requestInfo.getUserInfo().getUuid());
                    }
                }
            }

            if (needsUserResolution && userUuids.isEmpty()) {
                ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, true);
                GarbageResponse emptyResp = GarbageResponse.of(responseInfo, Collections.emptyList());
                emptyResp.setTotalCount(0);
                return emptyResp;
            }

            if (!userUuids.isEmpty()) {
                if (GrbgConstants.PROPERTY_TYPE_TENANT.equalsIgnoreCase(resolvedOwnerType)) {
                    criteria.setTenantUuids(userUuids);
                    criteria.setTenantUuid(userUuids.get(0));
                    criteria.setOwnerUuids(null);
                    criteria.setOwnerUuid(null);
                } else if (GrbgConstants.PROPERTY_TYPE_OWNER.equalsIgnoreCase(resolvedOwnerType)) {
                    criteria.setOwnerUuids(userUuids);
                    criteria.setOwnerUuid(userUuids.get(0));
                    criteria.setTenantUuids(null);
                    criteria.setTenantUuid(null);
                } else {
                    criteria.setOwnerUuids(userUuids);
                    criteria.setTenantUuids(userUuids);
                    criteria.setOwnerUuid(userUuids.get(0));
                    criteria.setTenantUuid(userUuids.get(0));
                }
            }
        }

        List<GarbageApplication> applications = garbageRepository.getGarbageApplications(criteria);
        if (CollectionUtils.isEmpty(applications)) {
            ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, true);
            GarbageResponse emptyResp = GarbageResponse.of(responseInfo, Collections.emptyList());
            emptyResp.setTotalCount(0);
            return emptyResp;
        }

        // Dynamically enrich contact and property details
        for (GarbageApplication application : applications) {
            showInWorkflowConnectionStatus(application);
            userService.enrichApplicationWithUserDetails(application, criteria, requestInfo);
            propertyService.enrichApplicationWithPropertyDetails(application, requestInfo);
        }

        boolean detailSearch = isDetailSearch(criteria);
        if (detailSearch) {
        // Link child tenant applications into owner's childGarbageApplications
        Map<String, List<GarbageApplication>> tenantAppsByProp = applications.stream()
                .filter(a -> a.getGarbageSpecification() != null && GrbgConstants.PROPERTY_TYPE_TENANT.equalsIgnoreCase(a.getGarbageSpecification().getPropertyType()))
                .filter(a -> StringUtils.isNotBlank(a.getPropertyId()))
                .collect(Collectors.groupingBy(GarbageApplication::getPropertyId));

        for (GarbageApplication app : applications) {
            if (app.getGarbageSpecification() != null && GrbgConstants.PROPERTY_TYPE_OWNER.equalsIgnoreCase(app.getGarbageSpecification().getPropertyType())) {
                List<GarbageApplication> children = tenantAppsByProp.get(app.getPropertyId());
                if (CollectionUtils.isEmpty(children) && StringUtils.isNotBlank(app.getPropertyId())) {
                    GarbageSearchCriteria childCrit = GarbageSearchCriteria.builder()
                            .tenantId(app.getTenantId())
                            .propertyId(Collections.singletonList(app.getPropertyId()))
                            .isSchedulerCall(true)
                            .build();
                    List<GarbageApplication> propApps = garbageRepository.getGarbageApplications(childCrit);
                    if (!CollectionUtils.isEmpty(propApps)) {
                        children = propApps.stream()
                                .filter(c -> app.getApplicationNo() != null && app.getApplicationNo().equalsIgnoreCase(c.getParentApplicationNo()))
                                .collect(Collectors.toList());
                        if (!CollectionUtils.isEmpty(children)) {
                            for (GarbageApplication child : children) {
                                showInWorkflowConnectionStatus(child);
                                userService.enrichApplicationWithUserDetails(child, criteria, requestInfo);
                                if (child.getPropertyLocation() == null && app.getPropertyLocation() != null) {
                                    child.setPropertyLocation(app.getPropertyLocation());
                                }
                            }
                        }
                    }
                }
                if (!CollectionUtils.isEmpty(children)) {
                    app.setChildGarbageApplications(new ArrayList<>(children));
                }
            }
        }
        }

        boolean citizenRestricted = isCitizenSearch(requestInfo);
        if (citizenRestricted) {
            String callerUuid = requestInfo.getUserInfo().getUuid();
            applications = applications.stream()
                    .filter(app -> matchesCitizenUuid(app, callerUuid))
                    .collect(Collectors.toList());
            if (CollectionUtils.isEmpty(applications)) {
                ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, true);
                GarbageResponse emptyResp = GarbageResponse.of(responseInfo, Collections.emptyList());
                emptyResp.setTotalCount(0);
                return emptyResp;
            }
        }

        if (!detailSearch) {
            for (GarbageApplication application : applications) {
                retainBasicDetails(application);
            }
        }

        Integer totalCount = citizenRestricted ? applications.size() : garbageRepository.getApplicationsCount(criteria);
        ResponseInfo responseInfo = responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, true);
        GarbageResponse response = GarbageResponse.of(responseInfo, applications);
        if (totalCount != null) {
            response.setTotalCount(totalCount);
        }
        return response;
    }

    /** {@inheritDoc} */
    @Override
    public Integer getApplicationsCount(GarbageSearchCriteria criteria, RequestInfo requestInfo) {
        requireCaller(requestInfo, "User context is required to count garbage applications");
        if (criteria == null) {
            criteria = new GarbageSearchCriteria();
        }
        if (!hasWorkflowRole(requestInfo.getUserInfo())) {
            criteria.setLimit(100000L);
            criteria.setOffset(0L);
        }
        GarbageResponse response = search(criteria, requestInfo);
        return response.getTotalCount() == null ? 0 : response.getTotalCount();
    }

    private boolean isCitizenSearch(RequestInfo requestInfo) {
        return !hasWorkflowRole(requestInfo.getUserInfo());
    }

    private void requireCaller(RequestInfo requestInfo, String message) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            throw new CustomException(GrbgConstants.ERROR_UNAUTHORIZED_CONNECTION_ACTION, message);
        }
    }

    private boolean hasWorkflowRole(org.egov.common.contract.request.User user) {
        if (user == null || CollectionUtils.isEmpty(user.getRoles()) || CollectionUtils.isEmpty(config.getEmployeeRoles())) {
            return false;
        }
        for (Role role : user.getRoles()) {
            if (role == null || StringUtils.isBlank(role.getCode())) {
                continue;
            }
            for (String employeeRole : config.getEmployeeRoles()) {
                if (StringUtils.isNotBlank(employeeRole) && role.getCode().equalsIgnoreCase(employeeRole.trim())) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isDetailSearch(GarbageSearchCriteria criteria) {
        return criteria != null && (!CollectionUtils.isEmpty(criteria.getResolvedApplicationNumbers())
                || !CollectionUtils.isEmpty(criteria.getResolvedGarbageNumbers()));
    }

    private void retainBasicDetails(GarbageApplication app) {
        if (app == null) {
            return;
        }
        app.setDocuments(new ArrayList<>());
        app.setConnectionLogs(new ArrayList<>());
        app.setChildGarbageApplications(new ArrayList<>());
        app.setAdditionalDetail(null);
    }

    private boolean matchesCitizenUuid(GarbageApplication app, String callerUuid) {
        if (app == null || StringUtils.isBlank(callerUuid)) {
            return false;
        }
        if (callerUuid.equalsIgnoreCase(app.getOwnerUuid()) || callerUuid.equalsIgnoreCase(app.getTenantUuid())) {
            return true;
        }
        if (app.getAuditDetails() != null && callerUuid.equalsIgnoreCase(app.getAuditDetails().getCreatedBy())) {
            return true;
        }
        if (app.getAdditionalDetail() != null && app.getAdditionalDetail().has("coOwners")
                && app.getAdditionalDetail().get("coOwners").isArray()) {
            for (com.fasterxml.jackson.databind.JsonNode coOwner : app.getAdditionalDetail().get("coOwners")) {
                if (callerUuid.equalsIgnoreCase(coOwner.path("uuid").asText(null))) {
                    return true;
                }
            }
        }
        return false;
    }

    private void assertCallerCanUpdateUser(RequestInfo requestInfo, User user) {
        requireCaller(requestInfo, "User context is required to update a user profile");
        if (user == null || StringUtils.isBlank(user.getUuid())) {
            throw new CustomException(GrbgConstants.ERROR_UNAUTHORIZED_CONNECTION_ACTION,
                    "User context is required to update a user profile");
        }
        String callerType = requestInfo.getUserInfo().getType();
        if (hasWorkflowRole(requestInfo.getUserInfo())
                || GrbgConstants.USER_TYPE_EMPLOYEE.equalsIgnoreCase(callerType)
                || GrbgConstants.USER_TYPE_CITIZEN.equalsIgnoreCase(callerType)
                || user.getUuid().equalsIgnoreCase(requestInfo.getUserInfo().getUuid())) {
            return;
        }
        throw new CustomException(GrbgConstants.ERROR_UNAUTHORIZED_CONNECTION_ACTION,
                "A profile can be updated only by a citizen, that user, or a garbage employee");
    }

    private void assertLinkedApplicationUser(GarbageApplication existingApp, User user) {
        boolean linked = user != null && StringUtils.isNotBlank(user.getUuid())
                && (user.getUuid().equalsIgnoreCase(existingApp.getOwnerUuid())
                || user.getUuid().equalsIgnoreCase(existingApp.getTenantUuid()));
        if (!linked) {
            throw new CustomException(GrbgConstants.ERROR_UNAUTHORIZED_CONNECTION_ACTION,
                    "The mobile number does not belong to the owner or tenant of this application");
        }
    }

    private void validateOwnerAuthorization(GarbageApplication existingApp, RequestInfo requestInfo) {
        if (requestInfo == null || requestInfo.getUserInfo() == null) {
            throw new CustomException(GrbgConstants.ERROR_UNAUTHORIZED_CONNECTION_ACTION,
                    "User context is required to perform connection lifecycle actions.");
        }

        String callerUuid = requestInfo.getUserInfo().getUuid();
        String callerMobile = requestInfo.getUserInfo().getMobileNumber();

        if (GrbgConstants.USER_TYPE_EMPLOYEE.equalsIgnoreCase(requestInfo.getUserInfo().getType())) {
            return;
        }
        if (!CollectionUtils.isEmpty(requestInfo.getUserInfo().getRoles())) {
            boolean isStaff = requestInfo.getUserInfo().getRoles().stream()
                    .map(Role::getCode)
                    .anyMatch(r -> r.startsWith("GC_") || GrbgConstants.USER_TYPE_EMPLOYEE.equalsIgnoreCase(r));
            if (isStaff) {
                return;
            }
        }

        if (StringUtils.isNotBlank(existingApp.getOwnerUuid()) && existingApp.getOwnerUuid().equals(callerUuid)) {
            return;
        }

        if (StringUtils.isNotBlank(callerMobile) && StringUtils.isNotBlank(existingApp.getOwnerUuid())) {
            User ownerUser = userService.fetchExistingUserByMobile(existingApp.getTenantId(), callerMobile, requestInfo);
            if (ownerUser != null && existingApp.getOwnerUuid().equals(ownerUser.getUuid())) {
                return;
            }
        }

        if (existingApp.getAdditionalDetail() != null && existingApp.getAdditionalDetail().has("coOwners")) {
            com.fasterxml.jackson.databind.JsonNode coOwnersNode = existingApp.getAdditionalDetail().get("coOwners");
            if (coOwnersNode != null && coOwnersNode.isArray()) {
                for (com.fasterxml.jackson.databind.JsonNode coOwner : coOwnersNode) {
                    String coUuid = coOwner.path("uuid").asText(null);
                    String coMobile = coOwner.path("mobileNumber").asText(null);
                    if ((StringUtils.isNotBlank(callerUuid) && callerUuid.equals(coUuid))
                            || (StringUtils.isNotBlank(callerMobile) && callerMobile.equals(coMobile))) {
                        return;
                    }
                }
            }
        }

        log.warn("Unauthorized connection action attempt by user {} on application {}", callerUuid, existingApp.getApplicationNo());
        throw new CustomException(GrbgConstants.ERROR_UNAUTHORIZED_CONNECTION_ACTION,
                "Disconnection, Reconnection, and Permanent Disconnection can ONLY be performed by the registered PROPERTY OWNER.");
    }

    private void validateArrearsCleared(GarbageApplication app, RequestInfo requestInfo, String action) {
        List<Demand> demands = demandRepository.searchAllDemands(requestInfo, app.getTenantId(),
                app.getApplicationNo(), config.getBusinessService(), true);
        if (!CollectionUtils.isEmpty(demands)) {
            for (Demand demand : demands) {
                if (demand.getStatus() != null && GrbgConstants.STATUS_ACTIVE.equalsIgnoreCase(demand.getStatus().toString())) {
                    BigDecimal totalDue = BigDecimal.ZERO;
                    if (!CollectionUtils.isEmpty(demand.getDemandDetails())) {
                        for (org.egov.garbageservice.web.models.billing.DemandDetail detail : demand.getDemandDetails()) {
                            if (detail == null) continue;
                            BigDecimal tax = detail.getTaxAmount() != null ? detail.getTaxAmount() : BigDecimal.ZERO;
                            BigDecimal collection = detail.getCollectionAmount() != null ? detail.getCollectionAmount() : BigDecimal.ZERO;
                            BigDecimal due = tax.subtract(collection);
                            if (due.compareTo(BigDecimal.ZERO) > 0) {
                                totalDue = totalDue.add(due);
                            }
                        }
                    }
                    if (totalDue.compareTo(BigDecimal.ZERO) > 0) {
                        String verb = GrbgConstants.ACTION_RECONNECT.equalsIgnoreCase(action)
                                ? "reconnect"
                                : GrbgConstants.ACTION_PERMANENT_DISCONNECT.equalsIgnoreCase(action)
                                ? "permanently disconnect"
                                : "disconnect";
                        throw new CustomException(GrbgConstants.ERROR_PENDING_ARREARS_EXIST,
                                "Please clear previous due of Rs " + totalDue.toPlainString() + " before you can " + verb + " the service.");
                    }
                }
            }
        }
    }

    private List<GarbageApplication> flattenApplications(List<GarbageApplication> applications) {
        if (CollectionUtils.isEmpty(applications)) {
            return Collections.emptyList();
        }
        List<GarbageApplication> flattened = new ArrayList<>();
        for (GarbageApplication app : applications) {
            flattened.add(app);

            if (!CollectionUtils.isEmpty(app.getChildGarbageApplications())) {
                for (GarbageApplication child : app.getChildGarbageApplications()) {
                    enrichChildFromParent(app, child);
                    flattened.add(child);
                }
            }
        }
        return flattened;
    }

    private void enrichChildFromParent(GarbageApplication parent, GarbageApplication child) {
        if (StringUtils.isBlank(child.getPropertyId())) {
            child.setPropertyId(parent.getPropertyId());
        }
        if (StringUtils.isBlank(child.getTenantId())) {
            child.setTenantId(parent.getTenantId());
        }
        if (child.getPropertyLocation() == null) {
            child.setPropertyLocation(parent.getPropertyLocation());
        }
        if (child.getGarbageSpecification() == null) {
            if (parent.getGarbageSpecification() != null) {
                child.setGarbageSpecification(parent.getGarbageSpecification().toBuilder()
                        .id(null)
                        .propertyType(GrbgConstants.PROPERTY_TYPE_TENANT)
                        .floorNo(child.getFloorNo())
                        .build());
            } else {
                child.setGarbageSpecification(GarbageSpecification.builder()
                        .propertyType(GrbgConstants.PROPERTY_TYPE_TENANT)
                        .floorNo(child.getFloorNo())
                        .build());
            }
        } else {
            child.getGarbageSpecification().setPropertyType(GrbgConstants.PROPERTY_TYPE_TENANT);
            if (StringUtils.isNotBlank(child.getFloorNo())) {
                child.getGarbageSpecification().setFloorNo(child.getFloorNo());
            }
            if (parent.getGarbageSpecification() != null) {
                if (StringUtils.isBlank(child.getGarbageSpecification().getCollectionType())) {
                    child.getGarbageSpecification().setCollectionType(parent.getGarbageSpecification().getCollectionType());
                }
                if (StringUtils.isBlank(child.getGarbageSpecification().getCategory())) {
                    child.getGarbageSpecification().setCategory(parent.getGarbageSpecification().getCategory());
                }
                if (StringUtils.isBlank(child.getGarbageSpecification().getSubCategory())) {
                    child.getGarbageSpecification().setSubCategory(parent.getGarbageSpecification().getSubCategory());
                }
                if (StringUtils.isBlank(child.getGarbageSpecification().getSubCategoryType())) {
                    child.getGarbageSpecification().setSubCategoryType(parent.getGarbageSpecification().getSubCategoryType());
                }
            }
        }
        if (child.getWorkflow() == null && parent.getWorkflow() != null) {
            child.setWorkflow(WorkflowRequest.builder().action(parent.getWorkflow().getAction()).build());
        }
    }


    /** {@inheritDoc} */
    @Override
    public List<GarbageConnectionLog> searchConnectionHistory(String propertyId, String applicationNo, RequestInfo requestInfo) {
        requireCaller(requestInfo, "User context is required to search connection history");
        if (StringUtils.isBlank(propertyId) && StringUtils.isBlank(applicationNo)) {
            throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST, "propertyId or applicationNo is required");
        }
        List<GarbageConnectionLog> logs = garbageRepository.getConnectionLogs(propertyId, applicationNo);
        if (hasWorkflowRole(requestInfo.getUserInfo())) {
            return logs;
        }
        GarbageSearchCriteria criteria = GarbageSearchCriteria.builder()
                .propertyId(StringUtils.isBlank(propertyId) ? null : Collections.singletonList(propertyId))
                .applicationNumber(StringUtils.isBlank(applicationNo) ? null : Collections.singletonList(applicationNo))
                .isSchedulerCall(true)
                .build();
        String callerUuid = requestInfo.getUserInfo().getUuid();
        Set<String> allowedApplicationNos = garbageRepository.getGarbageApplications(criteria).stream()
                .filter(app -> matchesCitizenUuid(app, callerUuid))
                .map(GarbageApplication::getApplicationNo)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.toSet());
        if (allowedApplicationNos.isEmpty()) {
            throw new CustomException(GrbgConstants.ERROR_UNAUTHORIZED_CONNECTION_ACTION,
                    "Connection history is limited to the owner, tenant, or co-owner of the application");
        }
        return logs.stream()
                .filter(logEntry -> allowedApplicationNos.contains(logEntry.getApplicationNo()))
                .collect(Collectors.toList());
    }

    /** {@inheritDoc} */
    @Override
    public List<GarbageMonthlyRentPayment> searchBills(String applicationNo, String tenantId, RequestInfo requestInfo) {
        requireCaller(requestInfo, "User context is required to search bills");
        if (StringUtils.isBlank(applicationNo)) {
            throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST, "applicationNo is required to search bills");
        }
        if (!hasWorkflowRole(requestInfo.getUserInfo())) {
            GarbageSearchCriteria criteria = GarbageSearchCriteria.builder()
                    .tenantId(tenantId)
                    .applicationNumber(Collections.singletonList(applicationNo))
                    .isSchedulerCall(true)
                    .build();
            String callerUuid = requestInfo.getUserInfo().getUuid();
            boolean allowed = garbageRepository.getGarbageApplications(criteria).stream()
                    .anyMatch(app -> matchesCitizenUuid(app, callerUuid));
            if (!allowed) {
                throw new CustomException(GrbgConstants.ERROR_UNAUTHORIZED_CONNECTION_ACTION,
                        "Bills are limited to the owner, tenant, or co-owner of the application");
            }
        }
        return garbageRepository.getMonthlyPayments(applicationNo, tenantId);
    }

    /** {@inheritDoc} */
    @Override
    public FeeEstimateResponse getFeeEstimate(String applicationNo, String tenantId, String billNo, RequestInfo requestInfo) {
        requireCaller(requestInfo, "User context is required to view fee estimate");
        if (StringUtils.isBlank(applicationNo) || StringUtils.isBlank(tenantId) || StringUtils.isBlank(billNo)) {
            throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST, "applicationNo, tenantId and billNo are required to view fee estimate");
        }
        GarbageSearchCriteria criteria = GarbageSearchCriteria.builder()
                .tenantId(tenantId)
                .applicationNumber(Collections.singletonList(applicationNo))
                .isSchedulerCall(true)
                .build();
        List<GarbageApplication> applications = garbageRepository.getGarbageApplications(criteria);
        if (CollectionUtils.isEmpty(applications)) {
            throw new CustomException(GrbgConstants.ERROR_INVALID_APPLICATION, "Garbage application not found");
        }
        GarbageApplication app = applications.get(0);
        if (!hasWorkflowRole(requestInfo.getUserInfo())
                && !matchesCitizenUuid(app, requestInfo.getUserInfo().getUuid())) {
            throw new CustomException(GrbgConstants.ERROR_UNAUTHORIZED_CONNECTION_ACTION,
                    "Fee estimate is limited to the owner, tenant, or co-owner of the application");
        }
        List<GarbageMonthlyRentPayment> bills = garbageRepository.getMonthlyPayments(app.getApplicationNo(), app.getTenantId());
        GarbageMonthlyRentPayment bill = null;
        if (!CollectionUtils.isEmpty(bills)) {
            for (GarbageMonthlyRentPayment monthlyBill : bills) {
                if (billNo.equals(monthlyBill.getBillNo())) {
                    bill = monthlyBill;
                    break;
                }
            }
        }
        if (bill == null) {
            throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST, "Garbage bill not found");
        }
        return FeeEstimateResponse.builder()
                .responseInfo(responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, true))
                .applicationNo(app.getApplicationNo())
                .estimate(buildFeeEstimateRows(app, requestInfo, bill))
                .build();
    }

    private Demand findBillDemand(GarbageApplication app, GarbageMonthlyRentPayment bill, RequestInfo requestInfo) {
        if (StringUtils.isBlank(bill.getDemandId())) {
            throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST, "Garbage bill demand not found");
        }
        List<Demand> demands = demandRepository.searchAllDemands(
                requestInfo, app.getTenantId(), app.getApplicationNo(), config.getBusinessService(), false);
        if (!CollectionUtils.isEmpty(demands)) {
            for (Demand demand : demands) {
                if (bill.getDemandId().equals(demand.getId())) {
                    return demand;
                }
            }
        }
        throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST, "Garbage bill demand not found");
    }

    private BigDecimal demandTaxAmount(Demand demand, String taxHead) {
        BigDecimal amount = BigDecimal.ZERO;
        if (demand == null || CollectionUtils.isEmpty(demand.getDemandDetails())) {
            return amount;
        }
        for (DemandDetail detail : demand.getDemandDetails()) {
            if (detail != null && taxHead.equalsIgnoreCase(detail.getTaxHeadMasterCode()) && detail.getTaxAmount() != null) {
                amount = amount.add(detail.getTaxAmount());
            }
        }
        return amount;
    }


    /** Tenant fee uses the floors occupied by that tenant, not the property unit count. */
    private void applyTenantOccupiedUnitCount(List<GarbageApplication> applications) {
        if (CollectionUtils.isEmpty(applications)) {
            return;
        }
        for (GarbageApplication app : applications) {
            if (app == null || app.getGarbageSpecification() == null) {
                continue;
            }
            boolean tenantApp = Boolean.FALSE.equals(app.getIsOwner())
                    || GrbgConstants.PROPERTY_TYPE_TENANT.equalsIgnoreCase(app.getGarbageSpecification().getPropertyType());
            if (!tenantApp) {
                continue;
            }
            String floorNo = StringUtils.isNotBlank(app.getFloorNo()) ? app.getFloorNo() : app.getGarbageSpecification().getFloorNo();
            List<String> floors = parseFloorTokens(floorNo);
            if (!floors.isEmpty()) {
                app.getGarbageSpecification().setNo_of_units(floors.size());
            }
        }
    }

    private List<String> parseFloorTokens(String floorNo) {
        if (StringUtils.isBlank(floorNo)
                || GrbgConstants.FLOOR_NONE.equalsIgnoreCase(floorNo.trim())
                || GrbgConstants.FLOOR_NULL.equalsIgnoreCase(floorNo.trim())) {
            return Collections.emptyList();
        }
        return Arrays.stream(floorNo.split(","))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .collect(Collectors.toList());
    }

    private void normalizeAndAllocateFloors(GarbageRequest garbageRequest) {
        if (garbageRequest == null || CollectionUtils.isEmpty(garbageRequest.getGarbageApplications())) {
            return;
        }

        // Ensure owner applications precede tenant applications for each property
        List<GarbageApplication> ordered = new ArrayList<>(garbageRequest.getGarbageApplications());
        ordered.sort(Comparator.comparing(app -> Boolean.TRUE.equals(app.getIsOwner()) ? 0 : 1));
        garbageRequest.setGarbageApplications(ordered);

        Map<String, List<GarbageApplication>> appsByProperty = new LinkedHashMap<>();
        for (GarbageApplication app : ordered) {
            String propId = StringUtils.isNotBlank(app.getPropertyId()) ? app.getPropertyId() : GrbgConstants.DEFAULT_STRING;
            appsByProperty.computeIfAbsent(propId, k -> new ArrayList<>()).add(app);
        }

        for (Map.Entry<String, List<GarbageApplication>> entry : appsByProperty.entrySet()) {
            List<GarbageApplication> propApps = entry.getValue();
            Set<String> usedFloors = new HashSet<>();
            String tenantId = propApps.get(0).getTenantId();
            List<String> propertyFloors = propertyService.fetchPropertyFloors(tenantId, entry.getKey(), garbageRequest.getRequestInfo());

            for (GarbageApplication existing : getActivePropertyApplications(tenantId, entry.getKey())) {
                usedFloors.addAll(parseFloorTokens(existing.getFloorNo()));
            }

            // 1. Process owner application first
            for (GarbageApplication app : propApps) {
                boolean isOwner = Boolean.TRUE.equals(app.getIsOwner());
                if (isOwner) {
                    String floor = app.getFloorNo();
                    if (GrbgConstants.FLOOR_NONE.equalsIgnoreCase(floor) || GrbgConstants.FLOOR_NULL.equalsIgnoreCase(floor)
                            || StringUtils.isBlank(floor)) {
                        floor = null;
                    }
                    app.setFloorNo(floor);
                    if (app.getGarbageSpecification() != null) {
                        app.getGarbageSpecification().setFloorNo(floor);
                    }
                    usedFloors.addAll(parseFloorTokens(floor));
                }
            }

            // 2. Process non-owner (tenant) applications
            for (GarbageApplication app : propApps) {
                boolean isOwner = Boolean.TRUE.equals(app.getIsOwner());
                if (!isOwner) {
                    String floor = app.getFloorNo();
                    List<String> tenantTokens = parseFloorTokens(floor);
                    if (tenantTokens.isEmpty()) {
                        floor = propertyFloors.stream()
                                .filter(propertyFloor -> !usedFloors.contains(propertyFloor))
                                .findFirst()
                                .orElseThrow(() -> new CustomException(GrbgConstants.ERROR_DUPLICATE_APPLICATION,
                                        "No vacant unit is available for Property: " + app.getPropertyId()));
                    }
                    app.setFloorNo(floor);
                    if (app.getGarbageSpecification() != null) {
                        app.getGarbageSpecification().setFloorNo(floor);
                    }
                    usedFloors.addAll(parseFloorTokens(floor));
                }
            }
        }
    }

    private List<GarbageApplication> getActivePropertyApplications(String tenantId, String propertyId) {
        GarbageSearchCriteria criteria = GarbageSearchCriteria.builder()
                .tenantId(tenantId)
                .propertyId(Collections.singletonList(propertyId))
                .isSchedulerCall(true)
                .build();
        List<GarbageApplication> applications = garbageRepository.getGarbageApplications(criteria);
        if (CollectionUtils.isEmpty(applications)) {
            return Collections.emptyList();
        }
        return applications.stream()
                .filter(app -> !GrbgConstants.STATUS_REJECTED.equalsIgnoreCase(app.getStatus()))
                .filter(app -> !GrbgConstants.STATUS_PERMANENTLY_DISCONNECTED.equalsIgnoreCase(app.getConnectionStatus()))
                .collect(Collectors.toList());
    }

    private void validateCreateRequest(GarbageRequest request) {
        if (request == null || request.getRequestInfo() == null) {
            throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST, "RequestInfo cannot be null");
        }
        if (CollectionUtils.isEmpty(request.getGarbageApplications())) {
            throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST, "garbageApplications list cannot be empty");
        }

        // Check for duplicate or overlapping floors within the request itself
        Set<String> requestFloorKeys = new HashSet<>();
        for (GarbageApplication app : request.getGarbageApplications()) {
            String propId = StringUtils.isNotBlank(app.getPropertyId()) ? app.getPropertyId() : "";
            for (String token : parseFloorTokens(app.getFloorNo())) {
                String key = propId + "_" + token;
                if (!requestFloorKeys.add(key)) {
                    throw new CustomException(GrbgConstants.ERROR_DUPLICATE_APPLICATION,
                            "Multiple applications in the same request cannot share Property: " + propId + " and Floor: " + token);
                }
            }
        }

        for (GarbageApplication app : request.getGarbageApplications()) {
            if (StringUtils.isBlank(app.getTenantId())) {
                throw new CustomException(GrbgConstants.ERROR_INVALID_TENANT_ID, "TenantId is required for garbage application");
            }
            if (StringUtils.isBlank(app.getPropertyId())) {
                throw new CustomException(GrbgConstants.ERROR_INVALID_PROPERTY_ID, "PropertyId is mandatory for garbage application");
            }
            if (Boolean.TRUE.equals(app.getIsOwner())) {
                ApplicantDetail primaryApplicant = !CollectionUtils.isEmpty(app.getApplicantDetails())
                        ? app.getApplicantDetails().get(0)
                        : null;
                boolean hasMobile = primaryApplicant != null && StringUtils.isNotBlank(primaryApplicant.getMobileNumber());
                if (!hasMobile && StringUtils.isBlank(app.getOwnerUuid())) {
                    throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST,
                            "Owner mobile number or ownerUuid is required for owner garbage application");
                }
            }

            List<GarbageApplication> existingApps = getActivePropertyApplications(app.getTenantId(), app.getPropertyId());
            List<String> propertyFloors = propertyService.fetchPropertyFloors(app.getTenantId(), app.getPropertyId(), request.getRequestInfo());
            Set<String> occupiedFloors = existingApps.stream()
                    .flatMap(existing -> parseFloorTokens(existing.getFloorNo()).stream())
                    .collect(Collectors.toSet());
            boolean vacantFloorExists = propertyFloors.stream().anyMatch(floor -> !occupiedFloors.contains(floor));
            if (!existingApps.isEmpty() && !vacantFloorExists) {
                throw new CustomException(GrbgConstants.ERROR_DUPLICATE_APPLICATION,
                        "No vacant unit is available for Property: " + app.getPropertyId());
            }

            List<String> targetTokens = parseFloorTokens(app.getFloorNo());
            if (!targetTokens.isEmpty() && !targetTokens.stream().allMatch(propertyFloors::contains)) {
                throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST,
                        "Floor: " + app.getFloorNo() + " is not a unit of Property: " + app.getPropertyId());
            }
            if (!targetTokens.isEmpty() && targetTokens.stream().anyMatch(occupiedFloors::contains)) {
                throw new CustomException(GrbgConstants.ERROR_DUPLICATE_APPLICATION,
                        "An active garbage connection already exists for Property: " + app.getPropertyId() + " on Floor: " + app.getFloorNo());
            }
            if (targetTokens.isEmpty() && Boolean.TRUE.equals(app.getIsOwner())) {
                boolean duplicateNonResidentOwner = existingApps.stream().anyMatch(existing ->
                        Boolean.TRUE.equals(existing.getIsOwner())
                                && StringUtils.isBlank(existing.getFloorNo()));
                if (duplicateNonResidentOwner) {
                    throw new CustomException(GrbgConstants.ERROR_DUPLICATE_APPLICATION,
                            "An active non-resident owner garbage application already exists for Property: " + app.getPropertyId());
                }
            }
        }
    }

    private void validateUpdateRequest(GarbageRequest request) {
        if (request == null || request.getRequestInfo() == null) {
            throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST, "RequestInfo cannot be null");
        }
        if (CollectionUtils.isEmpty(request.getGarbageApplications())) {
            throw new CustomException(GrbgConstants.ERROR_INVALID_REQUEST, "garbageApplications list cannot be empty");
        }
        for (GarbageApplication app : request.getGarbageApplications()) {
            if (StringUtils.isBlank(app.getApplicationNo()) && app.getId() == null) {
                throw new CustomException(GrbgConstants.ERROR_INVALID_APPLICATION, "ApplicationNo or ID is mandatory for update");
            }
        }
    }

    /** Existing in-progress applications were stored as INACTIVE; show them as IN_WORKFLOW. */
    private void showInWorkflowConnectionStatus(GarbageApplication app) {
        if (app == null || !GrbgConstants.SERVICE_STATUS_INACTIVE.equalsIgnoreCase(app.getConnectionStatus())) {
            return;
        }
        String status = app.getStatus();
        if (GrbgConstants.STATUS_APPROVED.equalsIgnoreCase(status)
                || GrbgConstants.STATUS_ACTIVE.equalsIgnoreCase(status)
                || GrbgConstants.STATUS_REJECTED.equalsIgnoreCase(status)
                || GrbgConstants.STATUS_DISCONNECTED.equalsIgnoreCase(status)
                || GrbgConstants.STATUS_PERMANENTLY_DISCONNECTED.equalsIgnoreCase(status)
                || GrbgConstants.STATUS_RECONNECTED.equalsIgnoreCase(status)) {
            return;
        }
        app.setConnectionStatus(GrbgConstants.SERVICE_STATUS_IN_WORKFLOW);
    }

    /** Builds label and value rows that explain one bill amount. */
    private List<FeeEstimateItem> buildFeeEstimateRows(GarbageApplication app, RequestInfo requestInfo, GarbageMonthlyRentPayment bill) {
        List<FeeEstimateItem> rows = new ArrayList<>();
        Demand demand = findBillDemand(app, bill, requestInfo);
        int units = app.getGarbageSpecification().getNo_of_units();
        if (GrbgConstants.PROPERTY_TYPE_TENANT.equalsIgnoreCase(app.getGarbageSpecification().getPropertyType())) {
            String floorNo = StringUtils.isNotBlank(app.getFloorNo()) ? app.getFloorNo() : app.getGarbageSpecification().getFloorNo();
            List<String> floors = parseFloorTokens(floorNo);
            if (!floors.isEmpty()) {
                units = floors.size();
            }
        }
        BigDecimal monthlyFee = demandTaxAmount(demand, ServiceConstants.GRBG_TAX_HEAD_CODE);
        BigDecimal unitRate = monthlyFee.divide(BigDecimal.valueOf(units), 2, RoundingMode.HALF_UP);
        BigDecimal rebate = demandTaxAmount(demand, ServiceConstants.GRBG_REBATE_FEE).abs();
        BigDecimal currentPayable = monthlyFee.subtract(rebate);
        BigDecimal penalty = bill.getPenaltyAmount();
        BigDecimal billAmount = bill.getBillAmount();
        BigDecimal paidAmount = bill.getPaidAmount();
        BigDecimal due = billAmount;
        if (paidAmount != null) {
            due = billAmount.subtract(paidAmount);
        }

        rows.add(FeeEstimateItem.builder().label("GC_UNIT_RATE").value(money(unitRate)).build());
        rows.add(FeeEstimateItem.builder().label("GC_NO_OF_UNITS").value(String.valueOf(units)).build());
        rows.add(FeeEstimateItem.builder()
                .label("GC_MONTHLY_FEE")
                .value(money(unitRate) + " × " + units + " = " + money(monthlyFee))
                .build());
        if (rebate.compareTo(BigDecimal.ZERO) > 0) {
            rows.add(FeeEstimateItem.builder().label("GC_REBATE").value("− " + money(rebate)).build());
        }
        if (billAmount != null && penalty != null) {
            BigDecimal arrears = billAmount.subtract(currentPayable).subtract(penalty);
            if (arrears.signum() < 0) {
                arrears = BigDecimal.ZERO;
            }
            if (arrears.compareTo(BigDecimal.ZERO) > 0) {
                rows.add(FeeEstimateItem.builder().label("GC_PREVIOUS_DUES").value(money(arrears)).build());
            }
        }
        if (penalty != null && penalty.compareTo(BigDecimal.ZERO) > 0) {
            rows.add(FeeEstimateItem.builder().label("GC_PENALTY").value(money(penalty)).build());
        }
        rows.add(FeeEstimateItem.builder().label("GC_BILL_AMOUNT").value(money(billAmount)).build());
        if (paidAmount != null && paidAmount.compareTo(BigDecimal.ZERO) > 0) {
            rows.add(FeeEstimateItem.builder().label("GC_AMOUNT_PAID").value(money(paidAmount)).build());
        }
        rows.add(FeeEstimateItem.builder().label("GC_AMOUNT_DUE").value(money(due)).build());
        return rows;
    }

    private String money(BigDecimal value) {
        return "₹" + value.stripTrailingZeros().toPlainString();
    }
}
