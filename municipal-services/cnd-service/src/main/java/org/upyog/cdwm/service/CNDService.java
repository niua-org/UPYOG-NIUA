package org.upyog.cdwm.service;

import java.util.List;

import org.egov.common.contract.request.RequestInfo;
import org.upyog.cdwm.web.models.CNDApplicationDetail;
import org.upyog.cdwm.web.models.CNDApplicationRequest;
import org.upyog.cdwm.web.models.CNDServiceSearchCriteria;

import digit.models.coremodels.PaymentRequest;

/**
 * Service interface for CND Waste Management application lifecycle operations
 * (create, summary search, detail search, count, and update).
 */
public interface CNDService {

    public CNDApplicationDetail createConstructionAndDemolitionRequest(CNDApplicationRequest cndApplicationRequest);

	List<CNDApplicationDetail> getCNDApplicationDetails(RequestInfo requestInfo,
			CNDServiceSearchCriteria cndServiceSearchCriteria);

	/**
	 * Searches CND applications with full address enrichment and batch decryption.
	 *
	 * @param requestInfo              The request info.
	 * @param cndServiceSearchCriteria The search criteria.
	 * @return List of enriched {@link CNDApplicationDetail}.
	 */
	List<CNDApplicationDetail> getCNDApplicationDetailsWithFullInfo(RequestInfo requestInfo,
			CNDServiceSearchCriteria cndServiceSearchCriteria);

	Integer getApplicationsCount(CNDServiceSearchCriteria cndServiceSearchCriteria, RequestInfo requestInfo);

	CNDApplicationDetail updateCNDApplicationDetails(CNDApplicationRequest cndApplicationRequest,
			PaymentRequest paymentRequest, String applicationStatus);
}
