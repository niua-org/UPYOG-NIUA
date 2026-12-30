package org.upyog.adv.repository;

import java.util.List;

import org.egov.common.contract.request.RequestInfo;
import org.upyog.adv.constants.BookingConstants;
import org.upyog.adv.util.UserUtil;

import digit.models.coremodels.UserDetailResponse;
import digit.models.coremodels.UserSearchRequest;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Repository;
import org.springframework.util.CollectionUtils;
import org.upyog.adv.config.BookingConfiguration;
import org.upyog.adv.web.models.RequestInfoWrapper;
import org.upyog.adv.web.models.billing.Demand;
import org.upyog.adv.web.models.billing.DemandRequest;
import org.upyog.adv.web.models.billing.DemandResponse;

import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Repository
@Slf4j
public class DemandRepository {

	private final ServiceRequestRepository serviceRequestRepository;

	private final BookingConfiguration config;

	private final ObjectMapper mapper;

	private final UserUtil userUtil;

	private final Map<String, User> cachedSystemUsers = new ConcurrentHashMap<>();

	/**
	 * Constructs a {@link DemandRepository} with all required dependencies.
	 */
	public DemandRepository(ServiceRequestRepository serviceRequestRepository, BookingConfiguration config,
			ObjectMapper mapper, UserUtil userUtil) {
		this.serviceRequestRepository = serviceRequestRepository;
		this.config = config;
		this.mapper = mapper;
		this.userUtil = userUtil;
	}

	/**
	 * Creates demand
	 * 
	 * @param requestInfo The RequestInfo of the calculation Request
	 * @param demands     The demands to be created
	 * @return The list of demand created
	 */
	public List<Demand> saveDemand(RequestInfo requestInfo, List<Demand> demand) {
		StringBuilder url = new StringBuilder(config.getBillingHost());
		url.append(config.getDemandCreateEndpoint());
		DemandRequest request = new DemandRequest(requestInfo, demand);
		log.debug("Request object for fetchResult: {}", request);
		log.debug("URL for fetchResult: {}", url);
		Object result = serviceRequestRepository.fetchResult(url, request);
		log.debug("Result from fetchResult method: {}", result);
		DemandResponse response = null;
		try {
			response = mapper.convertValue(result, DemandResponse.class);
			log.debug("Demand response mapper: {}", response);
		} catch (IllegalArgumentException e) {
			throw new CustomException("PARSING ERROR", "Failed to parse response of create demand");
		}
		return response.getDemands();
	}

	/**
	 * Updates the demand
	 * 
	 * @param requestInfo The RequestInfo of the calculation Request
	 * @param demands     The demands to be updated
	 * @return The list of demand updated
	 */
	public List<Demand> updateDemand(RequestInfo requestInfo, List<Demand> demands) {
		StringBuilder url = new StringBuilder(config.getBillingHost());
		url.append(config.getDemandUpdateEndpoint());
		DemandRequest request = new DemandRequest(requestInfo, demands);
		Object result = serviceRequestRepository.fetchResult(url, request);
		DemandResponse response = null;
		try {
			response = mapper.convertValue(result, DemandResponse.class);
		} catch (IllegalArgumentException e) {
			throw new CustomException("PARSING ERROR", "Failed to parse response of update demand");
		}
		return response.getDemands();

	}

	/**
	 * Searches demands in {@code billing-service} for a given tenant and consumer code.
	 *
	 * @param requestInfo     request metadata
	 * @param tenantId        tenant identifier
	 * @param consumerCode    booking number / consumer code
	 * @param businessService business service code
	 * @return list of matching {@link Demand} records
	 */
	public List<Demand> searchDemand(RequestInfo requestInfo, String tenantId, String consumerCode,
			String businessService) {
		StringBuilder url = new StringBuilder(config.getBillingHost())
				.append(config.getDemandSearchEndpoint())
				.append("?tenantId=").append(tenantId)
				.append("&consumerCode=").append(consumerCode)
				.append("&businessService=").append(businessService);
		Object result = serviceRequestRepository.fetchResult(url, RequestInfoWrapper.builder().requestInfo(requestInfo).build());
		if (result == null) {
			return List.of();
		}
		DemandResponse response = mapper.convertValue(result, DemandResponse.class);
		return response != null && response.getDemands() != null ? response.getDemands() : List.of();
	}

	/**
	 * Cancels all active demands for an expired booking so the corresponding bill is cancelled.
	 *
	 * @param tenantId     tenant identifier
	 * @param consumerCode booking number / consumer code
	 */
	public void cancelDemand(String tenantId, String consumerCode) {
		if (tenantId == null || consumerCode == null) {
			return;
		}
		String stateTenantId = userUtil.getStateLevelTenant(tenantId);
		User systemUser = cachedSystemUsers.computeIfAbsent(stateTenantId, key -> {
			UserSearchRequest userSearchRequest = new UserSearchRequest();
			userSearchRequest.setUserType(config.getInternalMicroserviceUserType());
			userSearchRequest.setUserName(config.getInternalMicroserviceUserName());
			userSearchRequest.setTenantId(key);
			UserDetailResponse response = userUtil.userCall(userSearchRequest,
					new StringBuilder(config.getUserHost()).append(config.getUserSearchEndpoint()));
			if (response == null || CollectionUtils.isEmpty(response.getUser())) {
				throw new CustomException("SYSTEM_USER_NOT_FOUND",
						"System user not found: " + config.getInternalMicroserviceUserName());
			}
			return response.getUser().get(0);
		});
		RequestInfo requestInfo = RequestInfo.builder().userInfo(systemUser).build();
		List<Demand> demands = searchDemand(requestInfo, tenantId, consumerCode, config.getBusinessServiceName());
		if (CollectionUtils.isEmpty(demands)) {
			return;
		}
		demands.forEach(d -> d.setStatus(Demand.StatusEnum.CANCELLED));
		updateDemand(requestInfo, demands);
		log.info("Cancelled {} demand(s) for expired bookingNo: {}", demands.size(), consumerCode);
	}

}
