package org.egov.garbageservice.repository;

import org.egov.garbageservice.web.models.garbage.*;
import org.egov.garbageservice.web.models.user.*;
import org.egov.garbageservice.web.models.workflow.*;
import org.egov.garbageservice.web.models.billing.*;

import java.util.List;

/**
 * Repository interface for Garbage Service data persistence and retrieval,
 * structured after UPYOG municipal service patterns (e.g. TreePruningRepository).
 */
public interface GarbageRepository {

    /**
     * Publishes a new application for persister insert.
     *
     * @param garbageRequest applications to save
     */
    void saveGarbageApplication(GarbageRequest garbageRequest);

    /**
     * Publishes an application update for persister update.
     *
     * @param garbageRequest applications to update
     */
    void updateGarbageApplication(GarbageRequest garbageRequest);

    /**
     * Publishes a new connection log for disconnect, reconnect, or permanent disconnect.
     *
     * @param connectionLog log to insert
     */
    void saveConnectionLog(GarbageConnectionLog connectionLog);

    /**
     * Publishes a connection-log status change.
     *
     * @param connectionLog log to update
     */
    void updateConnectionLog(GarbageConnectionLog connectionLog);

    /**
     * Publishes a monthly rent payment row.
     *
     * @param monthlyRentPayment payment to insert
     */
    void saveMonthlyBill(GarbageMonthlyRentPayment monthlyRentPayment);

    /**
     * Publishes a scheduler bill-generation log.
     *
     * @param billGenerate scheduler log to insert
     */
    void saveBillGenerate(GarbageBillGenerate billGenerate);

    /**
     * Loads applications, specifications, documents, and connection logs for the criteria.
     *
     * @param criteria search filters
     * @return matching applications
     */
    List<GarbageApplication> getGarbageApplications(GarbageSearchCriteria criteria);

    /**
     * Counts applications that match the criteria.
     *
     * @param criteria search filters
     * @return matching count
     */
    Integer getApplicationsCount(GarbageSearchCriteria criteria);

    /**
     * Loads connection logs for a property or application number.
     *
     * @param propertyId property id, optional when applicationNo is set
     * @param applicationNo application number, optional when propertyId is set
     * @return connection logs, newest first
     */
    List<GarbageConnectionLog> getConnectionLogs(String propertyId, String applicationNo);

    /**
     * Loads monthly rent payment rows for an application.
     *
     * @param applicationNo garbage application number
     * @param tenantId tenant id, optional
     * @return payment rows
     */
    List<GarbageMonthlyRentPayment> getMonthlyPayments(String applicationNo, String tenantId);

}
