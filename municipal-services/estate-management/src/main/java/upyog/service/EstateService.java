package upyog.service;

import jakarta.validation.Valid;
import upyog.web.models.*;

/**
 * Business service contract for managing estate assets and allotments.
 */
public interface EstateService {

    /**
     * Creates a new estate asset and publishes it for persistence.
     *
     * @param request the asset creation request
     * @return the created {@link Asset}
     */
    Asset createAsset(@Valid AssetRequest request);

    /**
     * Creates a new allotment after resolving citizen identity, encrypting PII, and generating initial demand.
     *
     * @param request the allotment creation request
     * @return {@link AllotmentResponse} containing the created allotment
     */
    AllotmentResponse createAllotment(AllotmentRequest request);

    /**
     * Searches allotments returning summary fields only, scoped by caller authorization.
     *
     * @param request the allotment search request
     * @return {@link AllotmentResponse} containing summary allotments
     */
    AllotmentResponse searchAllotments(AllotmentSearchRequest request);

    /**
     * Searches allotments with full {@code egov-user} profile hydration and decrypted {@code additionalDetails} PII.
     *
     * @param request the allotment search request
     * @return {@link AllotmentResponse} containing enriched allotments
     */
    AllotmentResponse detailSearchAllotments(AllotmentSearchRequest request);

    /**
     * Counts allotments matching the authorization-scoped search criteria.
     *
     * @param request the allotment search request
     * @return total matching allotment count
     */
    long countAllotments(AllotmentSearchRequest request);

    /**
     * Updates an existing allotment while preserving server-owned identity fields and encrypting PII.
     *
     * @param request the allotment update request
     * @return {@link AllotmentResponse} containing the updated allotment
     */
    AllotmentResponse updateAllotment(AllotmentRequest request);

    /**
     * Searches estate assets matching the given criteria.
     *
     * @param searchRequest the asset search request
     * @return {@link AssetResponse} containing matching assets
     */
    AssetResponse searchAssets(AssetSearchRequest searchRequest);

    /**
     * Updates an existing estate asset.
     *
     * @param request the asset update request
     * @return the updated {@link Asset}
     */
    Asset updateAsset(@Valid AssetRequest request);

    /**
     * Batch-hydrates {@code alloteeName}/{@code mobileNo} from {@code egov-user} and batch-decrypts
     * {@code emailId}/{@code alternateMobileNo} on the given allotments.
     *
     * @param requestInfo the request info
     * @param allotments  the allotments to enrich
     */
    void hydrateProfileAndDecryptPii(org.egov.common.contract.request.RequestInfo requestInfo, java.util.List<Allotment> allotments);

    /**
     * Returns a minimized {@link org.egov.common.contract.request.RequestInfo} retaining only {@code userInfo.uuid}.
     *
     * @param source the source request info
     * @return minimized request info
     */
    org.egov.common.contract.request.RequestInfo minimizeRequestInfo(org.egov.common.contract.request.RequestInfo source);
}
