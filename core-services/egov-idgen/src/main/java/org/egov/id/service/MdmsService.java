package org.egov.id.service;

import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

import org.egov.id.model.IdRequest;
import org.egov.id.model.RequestInfo;
import org.egov.mdms.model.MasterDetail;
import org.egov.mdms.model.MdmsResponse;
import org.egov.mdms.service.MdmsClientService;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;

import lombok.extern.log4j.Log4j2;

@Service
@Log4j2
public class MdmsService {

	private final MdmsClientService mdmsClientService;

	private static final String TENANT_MASTER = "tenants";
	private static final String TENANT_MODULE = "tenant";
	private static final String FORMAT_MASTER = "IdFormat";
	private static final String FORMAT_MODULE = "common-masters";

	public MdmsService(MdmsClientService mdmsClientService) {
		this.mdmsClientService = mdmsClientService;
	}

	/**
	 * Fetches MDMS master records for the given tenant and master detail filters.
	 *
	 * @param requestInfo    API request metadata
	 * @param tenantId       tenant id for the MDMS query
	 * @param masterDetails  module to master-detail filter map
	 * @return MDMS response payload
	 */
	public MdmsResponse getMasterData(RequestInfo requestInfo, String tenantId,
			Map<String, List<MasterDetail>> masterDetails) {
		try {
			return mdmsClientService.getMaster(RequestInfo.toCommonRequestInfo(requestInfo), tenantId, masterDetails);
		} catch (IOException e) {
			log.error("Error occurred while fetching MDMS data", e);
			throw new CustomException("PARSING ERROR", "Failed to fetch MDMS data");
		}
	}

	/**
	 * Fetches the city code for the request tenant from MDMS.
	 *
	 * @param requestInfo API request metadata
	 * @param idRequest   id generation input (tenant and id name for MDMS filters)
	 * @return city code string
	 */
	public String getCity(RequestInfo requestInfo, IdRequest idRequest) {
		return resolveCityCode(doMdmsServiceCall(requestInfo, idRequest));
	}

	/**
	 * Fetches the id format for the given id name from MDMS.
	 *
	 * @param requestInfo API request metadata
	 * @param idRequest   id generation input
	 * @return format template string, or null when absent in MDMS
	 */
	public String getIdFormat(RequestInfo requestInfo, IdRequest idRequest) {
		return resolveIdFormat(doMdmsServiceCall(requestInfo, idRequest));
	}

	String resolveCityCode(Map<String, String> mdmsValues) {
		try {
			String cityCode = mdmsValues != null ? mdmsValues.get(TENANT_MASTER) : null;
			if (cityCode == null) {
				throw new CustomException("PARSING ERROR", "City code is Null/not valid");
			}
			return cityCode;
		} catch (CustomException e) {
			throw e;
		} catch (Exception e) {
			log.error("Error occurred while fetching city code", e);
			throw new CustomException("PARSING ERROR", "Failed to get citycode from MDMS");
		}
	}

	String resolveIdFormat(Map<String, String> mdmsValues) {
		try {
			if (mdmsValues != null) {
				return mdmsValues.get(FORMAT_MASTER);
			}
		} catch (Exception e) {
			log.error("Error while fetching id format", e);
			throw new CustomException("PARSING ERROR", "Failed to get formatid from MDMS");
		}
		return null;
	}

	/**
	 * Prepares the MDMS master filter and returns city code and id format values.
	 *
	 * @param requestInfo API request metadata
	 * @param idRequest   id generation input
	 * @return map of master name to resolved value (may be null on failed fetch)
	 */
	private Map<String, String> doMdmsServiceCall(RequestInfo requestInfo, IdRequest idRequest) {
		String idname = idRequest.getIdName();
		String tenantId = idRequest.getTenantId();

		String idFormatFromMdms = null;
		String cityCodeFromMdms = null;

		Map<String, List<MasterDetail>> masterDetails = new HashMap<>();

		List<MasterDetail> masterDetailListCity = new LinkedList<>();
		List<MasterDetail> masterDetailListFormat = new LinkedList<>();

		MasterDetail masterDetailForCity = MasterDetail.builder().name(TENANT_MASTER)
				.filter("[?(@.code=='" + tenantId + "')]").build();
		masterDetailListCity.add(masterDetailForCity);

		MasterDetail masterDetailForFormat = MasterDetail.builder().name(FORMAT_MASTER)
				.filter("[?(@.idname=='" + idname + "')]").build();
		masterDetailListFormat.add(masterDetailForFormat);

		masterDetails.put(TENANT_MODULE, masterDetailListCity);
		masterDetails.put(FORMAT_MODULE, masterDetailListFormat);

		try {
			MdmsResponse mdmsResponse = getMasterData(requestInfo, tenantId, masterDetails);
			if (mdmsResponse == null) {
				return Collections.emptyMap();
			}
			if (hasTenantCityData(mdmsResponse)) {
				DocumentContext documentContext = JsonPath
						.parse(mdmsResponse.getMdmsRes().get(TENANT_MODULE).get(TENANT_MASTER).get(0));
				cityCodeFromMdms = documentContext.read("$.city.code");
				log.debug("Found city code as - {}", cityCodeFromMdms);
			}
			if (hasFormatData(mdmsResponse)) {
				DocumentContext documentContext = JsonPath
						.parse(mdmsResponse.getMdmsRes().get(FORMAT_MODULE).get(FORMAT_MASTER).get(0));
				idFormatFromMdms = documentContext.read("$.format");
			}
		} catch (Exception e) {
			log.error("MDMS Fetch failed", e);
			throw new CustomException("PARSING ERROR", "Failed to get citycode/formatid from MDMS");
		}
		Map<String, String> mdmsCallMap = new HashMap<>();
		mdmsCallMap.put(FORMAT_MASTER, idFormatFromMdms);
		mdmsCallMap.put(TENANT_MASTER, cityCodeFromMdms);
		return mdmsCallMap;
	}

	static boolean hasTenantCityData(MdmsResponse mdmsResponse) {
		return mdmsResponse.getMdmsRes() != null && mdmsResponse.getMdmsRes().containsKey(TENANT_MODULE)
				&& mdmsResponse.getMdmsRes().get(TENANT_MODULE).containsKey(TENANT_MASTER)
				&& !mdmsResponse.getMdmsRes().get(TENANT_MODULE).get(TENANT_MASTER).isEmpty()
				&& mdmsResponse.getMdmsRes().get(TENANT_MODULE).get(TENANT_MASTER).get(0) != null;
	}

	static boolean hasFormatData(MdmsResponse mdmsResponse) {
		return mdmsResponse.getMdmsRes() != null && mdmsResponse.getMdmsRes().containsKey(FORMAT_MODULE)
				&& mdmsResponse.getMdmsRes().get(FORMAT_MODULE).containsKey(FORMAT_MASTER)
				&& !mdmsResponse.getMdmsRes().get(FORMAT_MODULE).get(FORMAT_MASTER).isEmpty()
				&& mdmsResponse.getMdmsRes().get(FORMAT_MODULE).get(FORMAT_MASTER).get(0) != null;
	}

}