package org.upyog.cdwm.repository;

import org.upyog.cdwm.web.models.CNDApplicationDetail;
import org.upyog.cdwm.web.models.CNDApplicationRequest;
import org.upyog.cdwm.web.models.CNDServiceSearchCriteria;
import org.upyog.cdwm.web.models.DocumentDetail;
import org.upyog.cdwm.web.models.FacilityCenterDetail;
import org.upyog.cdwm.web.models.WasteTypeDetail;

import java.util.List;

/**
 * Repository abstraction for persisting and querying CND Waste Management applications
 * and their child entities (waste types, documents, and facility center details).
 */
public interface CNDServiceRepository {

	/**
	 * Publishes a new CND application to the Kafka persister topic.
	 *
	 * @param cndApplicationRequest request containing the application to persist
	 */
	void saveCNDApplicationDetail(CNDApplicationRequest cndApplicationRequest);

	/**
	 * Queries CND applications matching the given search criteria.
	 *
	 * @param cndServiceSearchCriteria search filters and pagination parameters
	 * @return list of matching {@link CNDApplicationDetail} records
	 */
	List<CNDApplicationDetail> getCNDApplicationDetail(CNDServiceSearchCriteria cndServiceSearchCriteria);

	/**
	 * Counts total CND applications matching the given search criteria.
	 *
	 * @param criteria search filters
	 * @return total matching application count
	 */
	Integer getCNDApplicationsCount(CNDServiceSearchCriteria criteria);

	/**
	 * Publishes an updated CND application to the Kafka persister update topic.
	 *
	 * @param cndApplicationRequest request containing the updated application
	 */
	void updateCNDApplicationDetail(CNDApplicationRequest cndApplicationRequest);

	/**
	 * Persists additional waste type and document details for an existing application.
	 *
	 * @param wasteTypeDetails list of waste type details to save
	 * @param documentDetails list of document details to save
	 * @param applicationId parent application identifier
	 */
	void saveCNDWasteAndDocumentDetail(List<WasteTypeDetail> wasteTypeDetails, List<DocumentDetail> documentDetails,
			String applicationId);

	/**
	 * Retrieves waste type details for applications matching the search criteria.
	 *
	 * @param cndServiceSearchCriteria search filters
	 * @return list of {@link WasteTypeDetail} records
	 */
	List<WasteTypeDetail> getCNDWasteTypeDetail(CNDServiceSearchCriteria cndServiceSearchCriteria);
	
	/**
	 * Retrieves document details for applications matching the search criteria.
	 *
	 * @param cndServiceSearchCriteria search filters
	 * @return list of {@link DocumentDetail} records
	 */
	List<DocumentDetail> getCNDDocumentDetail(CNDServiceSearchCriteria cndServiceSearchCriteria);

	/**
	 * Retrieves facility center disposal details for applications matching the search criteria.
	 *
	 * @param cndServiceSearchCriteria search filters
	 * @return list of {@link FacilityCenterDetail} records
	 */
	List<FacilityCenterDetail> getCNDFacilityCenterDetail(CNDServiceSearchCriteria cndServiceSearchCriteria);

}
