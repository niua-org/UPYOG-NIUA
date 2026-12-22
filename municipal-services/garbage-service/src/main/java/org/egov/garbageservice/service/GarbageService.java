package org.egov.garbageservice.service;

import org.egov.common.contract.request.RequestInfo;
import org.egov.garbageservice.web.models.garbage.*;

import java.util.List;

/**
 * Service interface defining Garbage Service operations:
 * multi-application create, workflow updates, connection lifecycle (disconnect, reconnect, permanent),
 * and persona searches.
 */
public interface GarbageService {

    /**
     * Creates owner and tenant garbage applications.
     * Assigns a random id, application number, and garbage number, then persists the applications.
     *
     * @param garbageRequest create payload with request info and applications
     * @return created applications
     */
    GarbageResponse create(GarbageRequest garbageRequest);

    /**
     * Applies a workflow or connection-lifecycle action.
     * Disconnect, permanent disconnect, and reconnect are limited to the property owner.
     *
     * @param garbageRequest update payload including the workflow action
     * @return updated applications
     */
    GarbageResponse update(GarbageRequest garbageRequest);

    /**
     * Searches garbage applications for the caller.
     * Workflow roles see every match. Other users only see applications linked to their
     * owner, tenant, creator, or co-owner uuid. A search by application number or garbage
     * number keeps documents, connection logs, and child applications.
     *
     * @param criteria search filters
     * @param requestInfo caller context used for role and ownership checks
     * @return matching applications and total count
     */
    GarbageResponse search(GarbageSearchCriteria criteria, RequestInfo requestInfo);

    /**
     * Counts applications that match the search filters.
     *
     * @param criteria search filters
     * @param requestInfo caller context
     * @return matching application count
     */
    Integer getApplicationsCount(GarbageSearchCriteria criteria, RequestInfo requestInfo);

    /**
     * Returns disconnect and reconnect history for a property or application.
     *
     * @param propertyId property id, optional when applicationNo is set
     * @param applicationNo application number, optional when propertyId is set
     * @param requestInfo caller context
     * @return connection logs, newest first
     */
    List<GarbageConnectionLog> searchConnectionHistory(String propertyId, String applicationNo, RequestInfo requestInfo);

    /**
     * Returns monthly rent bills and payment rows for an application.
     *
     * @param applicationNo garbage application number
     * @param tenantId tenant id, optional
     * @param requestInfo caller context
     * @return bill and payment rows
     */
    List<GarbageMonthlyRentPayment> searchBills(String applicationNo, String tenantId, RequestInfo requestInfo);

    /**
     * Returns the fee estimate for one bill as label and value rows.
     *
     * @param applicationNo garbage application number
     * @param tenantId tenant id
     * @param billNo bill number from payment history
     * @param requestInfo caller context
     * @return estimate rows for that bill
     */
    FeeEstimateResponse getFeeEstimate(String applicationNo, String tenantId, String billNo, RequestInfo requestInfo);
}
