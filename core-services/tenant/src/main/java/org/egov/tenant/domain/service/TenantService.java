package org.egov.tenant.domain.service;

import java.util.ArrayList;
import java.util.List;

import org.egov.tenant.domain.exception.DuplicateTenantCodeException;
import org.egov.tenant.domain.exception.TenantInvalidCodeException;
import org.egov.tenant.domain.model.Tenant;
import org.egov.tenant.persistence.repository.MdmsRepository;
import org.egov.tenant.persistence.repository.TenantRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.egov.common.contract.request.RequestInfo;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import net.minidev.json.JSONArray;

@Service
public class TenantService {

	private final TenantRepository tenantRepository;
	private final MdmsRepository mdmsRepository;
	private final String tenantId;
	private final String moduleName;
	private final String masterDetailsName;
	private final String filterFieldName;

	public TenantService(TenantRepository tenantRepository,
			MdmsRepository mdmsRepository,
			@Value("${egov.services.tenantId}") String tenantId,
			@Value("${egov.services.moduleName}") String moduleName,
			@Value("${egov.services.masterDetailsName}") String masterDetailsName,
			@Value("${egov.services.filterFieldName}") String filterFieldName) {
		this.tenantRepository = tenantRepository;
		this.mdmsRepository = mdmsRepository;
		this.tenantId = tenantId;
		this.moduleName = moduleName;
		this.masterDetailsName = masterDetailsName;
		this.filterFieldName = filterFieldName;
	}

	public List<Tenant> getTenants(List<String> code, RequestInfo requestInfo) {

		JSONArray responseJSONArray;
		ObjectMapper mapper = new ObjectMapper();
		List<Tenant> tenantList = new ArrayList<>();

		responseJSONArray = mdmsRepository.getByCriteria(tenantId, moduleName, masterDetailsName, filterFieldName, code,
				requestInfo);

		if (responseJSONArray != null && !responseJSONArray.isEmpty()) {
			return mapper.convertValue(responseJSONArray, new TypeReference<>() {
			});
		}
		return tenantList;
	}

	public Tenant createTenant(Tenant tenant) {
		tenant.validate();
		validateDuplicateTenant(tenant);
		return tenantRepository.save(tenant);
	}

	public Tenant updateTenant(Tenant tenant) {
		tenant.validate();
		checkTenantExist(tenant);
		return tenantRepository.update(tenant);
	}

	private void validateDuplicateTenant(Tenant tenant) {
		if (tenantRepository.isTenantPresent(tenant.getCode()) > 0) {
			throw new DuplicateTenantCodeException(tenant);
		}
	}

	private void checkTenantExist(Tenant tenant) {
		if (tenantRepository.isTenantPresent(tenant.getCode()) <= 0) {
			throw new TenantInvalidCodeException(tenant);
		}
	}
}