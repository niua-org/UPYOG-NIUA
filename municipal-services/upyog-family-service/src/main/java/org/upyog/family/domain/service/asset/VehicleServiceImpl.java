package org.upyog.family.domain.service.asset;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.upyog.family.domain.model.asset.UserVehicle;
import org.upyog.family.persistence.repository.UserVehicleRepository;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.web.contract.asset.VehicleRequest;
import org.upyog.family.web.contract.asset.VehicleSearchCriteria;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Service implementation managing standalone CRUD operations and lifecycle status mutations for citizen vehicle assets.
 *
 * <p>Enforces:</p>
 * <ul>
 *   <li>Citizen existence validation in core {@code eg_user} registry.</li>
 *   <li>Mandatory vehicle registration number, vehicle type, and tenant identifier requirements.</li>
 *   <li>Ownership security boundaries preventing cross-citizen vehicle updates or deletions.</li>
 *   <li>Soft-deactivation setting {@code status = INACTIVE} with complete audit trail persistence.</li>
 *   <li>Registration Certificate (RC) document persistence and linking.</li>
 * </ul>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Service
@Slf4j
public class VehicleServiceImpl implements VehicleService {

    private final UserVehicleRepository vehicleRepository;
    private final AssetAuthorizationService assetAuthorizationService;

    /**
     * Constructs {@link VehicleServiceImpl} with persistence repository and authorization service.
     *
     * @param vehicleRepository         persistence repository for vehicle declarations
     * @param assetAuthorizationService centralized caller authorization and citizen validation service
     */
    @Autowired
    public VehicleServiceImpl(UserVehicleRepository vehicleRepository,
                              AssetAuthorizationService assetAuthorizationService) {
        this.vehicleRepository = vehicleRepository;
        this.assetAuthorizationService = assetAuthorizationService != null
                ? assetAuthorizationService
                : new AssetAuthorizationService(null, null);
    }

    /**
     * Creates a new vehicle declaration for a citizen.
     *
     * @param request vehicle creation request payload
     * @return persisted {@link UserVehicle} domain entity with populated IDs and audit timestamps
     */
    @Override
    @Transactional
    public UserVehicle createVehicle(VehicleRequest request) {
        if (request == null) {
            throw new CustomException(AssetConstants.ERROR_INVALID_VEHICLE_REQUEST, "Request payload cannot be null");
        }

        String callerUuid = assetAuthorizationService.resolveCallerUuid(request.getRequestInfo());
        UserVehicle veh = request.resolveVehicle();
        String userUuid = resolveVehicleOwnerUuid(request, veh, callerUuid);

        // Validate caller authorization: caller must be self, Head of Family for member, or privileged employee
        assetAuthorizationService.validateAssetAccess(callerUuid, userUuid, veh.getTenantId(), request.getRequestInfo());

        // Validate citizen exists in egov-user
        assetAuthorizationService.validateCitizenExists(userUuid, request.getRequestInfo());

        if (StringUtils.isBlank(veh.getVehicleNumber())
                || StringUtils.isBlank(veh.getVehicleType())
                || StringUtils.isBlank(veh.getTenantId())) {
            throw new CustomException(AssetConstants.ERROR_VEHICLE_MANDATORY_FIELDS, AssetConstants.MSG_VEHICLE_MANDATORY_FIELDS);
        }

        String actorUuid = callerUuid;

        // Uniqueness validation: Ensure vehicle is not already actively registered to another citizen
        String existingOwnerUuid = vehicleRepository.findActiveOwnerByVehicleNumber(veh.getVehicleNumber());
        if (StringUtils.isNotBlank(existingOwnerUuid) && !existingOwnerUuid.equals(userUuid)) {
            log.error("[VEHICLE-SERVICE] Vehicle number {} is already actively registered to citizen: {}",
                    veh.getVehicleNumber(), existingOwnerUuid);
            throw new CustomException(AssetConstants.ERROR_VEHICLE_ALREADY_REGISTERED,
                    AssetConstants.MSG_VEHICLE_ALREADY_REGISTERED + veh.getVehicleNumber());
        }

        assignVehicleId(veh, userUuid);

        veh.setUserUuid(userUuid);
        if (StringUtils.isBlank(veh.getStatus())) {
            veh.setStatus(AssetConstants.STATUS_ACTIVE_UPPERCASE);
        }
        veh.setCreatedBy(actorUuid);
        veh.setLastModifiedBy(actorUuid);

        // Attach Registration Certificate document if supplied
        String rcDocId = assetAuthorizationService.persistAssetDocument(
                veh.getRcDocument(), userUuid, veh.getTenantId(),
                AssetConstants.DOC_REF_TYPE_VEHICLE_RC, veh.getId(), actorUuid, request.getRequestInfo());
        if (StringUtils.isNotBlank(rcDocId)) {
            veh.setRcDocId(rcDocId);
        }

        vehicleRepository.saveVehicle(veh);
        log.info("[VEHICLE-SERVICE] Successfully queued vehicle ID: {} for citizen userUuid: {}",
                veh.getId(), userUuid);

        return veh;
    }

    /**
     * Updates an existing vehicle declaration for a citizen.
     *
     * @param request vehicle update request payload
     * @return updated {@link UserVehicle} domain entity
     */
    @Override
    @Transactional
    public UserVehicle updateVehicle(VehicleRequest request) {
        if (request == null) {
            throw new CustomException(AssetConstants.ERROR_INVALID_VEHICLE_REQUEST, "Request payload cannot be null");
        }

        String callerUuid = assetAuthorizationService.resolveCallerUuid(request.getRequestInfo());
        String vehicleId = request.resolveVehicleId();
        if (StringUtils.isBlank(vehicleId)) {
            throw new CustomException(AssetConstants.ERROR_INVALID_REQUEST, "Vehicle ID is required for update");
        }

        UserVehicle existing = vehicleRepository.findVehicleById(vehicleId);
        if (existing == null) {
            log.error("[VEHICLE-SERVICE] Vehicle not found with ID: {}", vehicleId);
            throw new CustomException(AssetConstants.ERROR_VEHICLE_NOT_FOUND, AssetConstants.MSG_VEHICLE_NOT_FOUND + vehicleId);
        }

        // Enforce caller authorization: caller must be owner, Head of Family for member, or privileged employee
        assetAuthorizationService.validateAssetAccess(callerUuid, existing.getUserUuid(), existing.getTenantId(), request.getRequestInfo());

        // Prevent cross-user ownership reassignment
        String requestedUserUuid = request.resolveUserUuid();
        if (StringUtils.isNotBlank(requestedUserUuid) && !requestedUserUuid.trim().equalsIgnoreCase(existing.getUserUuid())) {
            log.error("[VEHICLE-SERVICE] Ownership reassignment blocked: vehicle {} belongs to {} but update requested with userUuid {}",
                    vehicleId, existing.getUserUuid(), requestedUserUuid);
            throw new CustomException(AssetConstants.ERROR_UNAUTHORIZED_ACCESS, AssetConstants.MSG_VEHICLE_ACCESS_DENIED);
        }

        String actorUuid = callerUuid;
        UserVehicle incoming = request.resolveVehicle();
        mergeIncomingVehicleFields(existing, incoming, actorUuid);

        // Update Registration Certificate document if new document attached
        if (incoming.getRcDocument() != null && StringUtils.isNotBlank(incoming.getRcDocument().getFilestoreId())) {
            assetAuthorizationService.validateCitizenExists(existing.getUserUuid(), request.getRequestInfo());
            String rcDocId = assetAuthorizationService.persistAssetDocument(
                    incoming.getRcDocument(), existing.getUserUuid(), existing.getTenantId(),
                    AssetConstants.DOC_REF_TYPE_VEHICLE_RC, existing.getId(), actorUuid, request.getRequestInfo());
            existing.setRcDocId(rcDocId);
            existing.setRcDocument(incoming.getRcDocument());
        }

        vehicleRepository.saveVehicle(existing);
        log.info("[VEHICLE-SERVICE] Successfully queued vehicle update ID: {} for citizen: {}",
                existing.getId(), existing.getUserUuid());

        return existing;
    }

    /**
     * Searches vehicle declarations matching the specified criteria.
     *
     * @param criteria    query criteria filters
     * @param requestInfo standard UPYOG request context envelope
     * @return list of matching {@link UserVehicle} entities
     */
    @Override
    public List<UserVehicle> searchVehicles(VehicleSearchCriteria criteria, RequestInfo requestInfo) {
        if (requestInfo == null && criteria != null && criteria.getRequestInfo() != null) {
            requestInfo = criteria.getRequestInfo();
        }

        String callerUuid = assetAuthorizationService.resolveCallerUuid(requestInfo);
        criteria = unwrapVehicleSearchCriteria(criteria);

        // Enforce caller authorization and auto-scope unconstrained citizen searches
        assetAuthorizationService.scopeSearchCriteria(
                callerUuid,
                criteria.getUserUuid(),
                criteria.getUserUuids(),
                criteria.getTenantId(),
                requestInfo,
                criteria::setUserUuid
        );

        if (!assetAuthorizationService.isPrivilegedCaller(requestInfo)
                && StringUtils.isBlank(criteria.getUserUuid())
                && (criteria.getUserUuids() == null || criteria.getUserUuids().isEmpty())) {
            log.warn("[VEHICLE-SERVICE] Unscoped vehicle search attempted by citizen caller {}", callerUuid);
            throw new CustomException(AssetConstants.ERROR_UNAUTHORIZED_ACCESS,
                    "Citizen searches must be scoped to an authorized userUuid");
        }

        log.debug("[VEHICLE-SERVICE] Searching vehicles with criteria: userUuid={}, vehicleId={}, tenantId={}",
                criteria.getUserUuid(), criteria.getVehicleId(), criteria.getTenantId());

        return vehicleRepository.searchVehicles(criteria);
    }

    /**
     * Deactivates / soft-deletes a vehicle declaration by setting its status to {@code INACTIVE}.
     *
     * @param request vehicle delete/deactivation request payload
     * @return deactivated {@link UserVehicle} entity
     */
    @Override
    @Transactional
    public UserVehicle deleteVehicle(VehicleRequest request) {
        if (request == null) {
            throw new CustomException(AssetConstants.ERROR_INVALID_VEHICLE_REQUEST, "Request payload cannot be null");
        }

        String callerUuid = assetAuthorizationService.resolveCallerUuid(request.getRequestInfo());
        String vehicleId = request.resolveVehicleId();
        if (StringUtils.isBlank(vehicleId)) {
            throw new CustomException(AssetConstants.ERROR_INVALID_REQUEST, "Vehicle ID is required for deactivation");
        }

        UserVehicle existing = vehicleRepository.findVehicleById(vehicleId);
        if (existing == null) {
            log.error("[VEHICLE-SERVICE] Vehicle not found with ID: {}", vehicleId);
            throw new CustomException(AssetConstants.ERROR_VEHICLE_NOT_FOUND, AssetConstants.MSG_VEHICLE_NOT_FOUND + vehicleId);
        }

        // Enforce caller authorization: caller must be owner, Head of Family for member, or privileged employee
        assetAuthorizationService.validateAssetAccess(callerUuid, existing.getUserUuid(), existing.getTenantId(), request.getRequestInfo());

        String requestedUserUuid = request.resolveUserUuid();
        if (StringUtils.isNotBlank(requestedUserUuid) && !requestedUserUuid.trim().equalsIgnoreCase(existing.getUserUuid())) {
            log.error("[VEHICLE-SERVICE] Unauthorized deactivation attempt: vehicle {} belongs to {} but deletion requested with userUuid {}",
                    vehicleId, existing.getUserUuid(), requestedUserUuid);
            throw new CustomException(AssetConstants.ERROR_UNAUTHORIZED_ACCESS, AssetConstants.MSG_VEHICLE_ACCESS_DENIED);
        }

        String actorUuid = callerUuid;
        existing.setStatus(AssetConstants.STATUS_INACTIVE_UPPERCASE);
        existing.setLastModifiedBy(actorUuid);

        vehicleRepository.saveVehicle(existing);
        log.info("[VEHICLE-SERVICE] Soft-deactivated vehicle ID: {} for citizen: {}",
                existing.getId(), existing.getUserUuid());

        return existing;
    }

    private String resolveVehicleOwnerUuid(VehicleRequest request, UserVehicle veh, String callerUuid) {
        String userUuid = veh.getUserUuid();
        if (StringUtils.isNotBlank(userUuid)) {
            return userUuid;
        }
        if (assetAuthorizationService.isPrivilegedCaller(request.getRequestInfo())) {
            throw new CustomException(AssetConstants.ERROR_USER_UUID_REQUIRED, AssetConstants.MSG_CITIZEN_USER_UUID_REQUIRED);
        }
        veh.setUserUuid(callerUuid);
        return callerUuid;
    }

    private void assignVehicleId(UserVehicle veh, String userUuid) {
        if (StringUtils.isNotBlank(veh.getId())) {
            return;
        }
        if (StringUtils.isNotBlank(veh.getVehicleNumber())) {
            String existingId = vehicleRepository.findVehicleIdByUserAndNumber(userUuid, veh.getVehicleNumber());
            if (existingId != null) {
                veh.setId(existingId);
            }
        }
        if (StringUtils.isBlank(veh.getId())) {
            veh.setId(UUID.randomUUID().toString());
        }
    }

    private void mergeIncomingVehicleFields(UserVehicle existing, UserVehicle incoming, String actorUuid) {
        applyIncomingVehicleNumber(existing, incoming);
        if (StringUtils.isNotBlank(incoming.getPurchaseDate())) {
            existing.setPurchaseDate(incoming.getPurchaseDate().trim());
        }
        if (StringUtils.isNotBlank(incoming.getVehicleType())) {
            existing.setVehicleType(incoming.getVehicleType().trim());
        }
        if (StringUtils.isNotBlank(incoming.getMakerModel())) {
            existing.setMakerModel(incoming.getMakerModel().trim());
        }
        if (StringUtils.isNotBlank(incoming.getFuelType())) {
            existing.setFuelType(incoming.getFuelType().trim());
        }
        if (StringUtils.isNotBlank(incoming.getCategory())) {
            existing.setCategory(incoming.getCategory().trim());
        }
        if (StringUtils.isNotBlank(incoming.getStatus())) {
            existing.setStatus(incoming.getStatus().trim().toUpperCase());
        }
        if (incoming.getIsVerified() != null) {
            existing.setIsVerified(incoming.getIsVerified());
        }
        if (StringUtils.isNotBlank(incoming.getValidationSource())) {
            existing.setValidationSource(incoming.getValidationSource().trim());
        }
        if (incoming.getAdditionalDetails() != null) {
            existing.setAdditionalDetails(incoming.getAdditionalDetails());
        }
        existing.setLastModifiedBy(actorUuid);
    }

    private void applyIncomingVehicleNumber(UserVehicle existing, UserVehicle incoming) {
        if (StringUtils.isBlank(incoming.getVehicleNumber())
                || incoming.getVehicleNumber().trim().equalsIgnoreCase(existing.getVehicleNumber())) {
            return;
        }
        String incomingNum = incoming.getVehicleNumber().trim();
        String existingOwnerUuid = vehicleRepository.findActiveOwnerByVehicleNumber(incomingNum);
        if (StringUtils.isNotBlank(existingOwnerUuid) && !existingOwnerUuid.equals(existing.getUserUuid())) {
            log.error("[VEHICLE-SERVICE] Cannot update vehicle number to {}: already actively registered to citizen: {}",
                    incomingNum, existingOwnerUuid);
            throw new CustomException(AssetConstants.ERROR_VEHICLE_ALREADY_REGISTERED,
                    AssetConstants.MSG_VEHICLE_ALREADY_REGISTERED + incomingNum);
        }
        existing.setVehicleNumber(incomingNum);
    }

    private VehicleSearchCriteria unwrapVehicleSearchCriteria(VehicleSearchCriteria criteria) {
        if (criteria != null && criteria.getCriteria() != null) {
            VehicleSearchCriteria inner = criteria.getCriteria();
            if (inner.getRequestInfo() == null) {
                inner.setRequestInfo(criteria.getRequestInfo());
            }
            if (inner.getLimit() == null) {
                inner.setLimit(criteria.getLimit());
            }
            if (inner.getOffset() == null) {
                inner.setOffset(criteria.getOffset());
            }
            return inner;
        }
        return criteria != null ? criteria : new VehicleSearchCriteria();
    }
}
