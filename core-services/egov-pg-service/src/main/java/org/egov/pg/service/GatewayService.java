package org.egov.pg.service;

import lombok.extern.slf4j.Slf4j;
import org.egov.pg.constants.PgConstants;
import org.egov.pg.models.GatewayStatus;
import org.egov.pg.models.Refund;
import org.egov.pg.models.Transaction;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.util.*;

@Slf4j
@Service
public class GatewayService {


    private final List<Gateway> gateways;
    private Set<String> txnIdsKeySet = new LinkedHashSet<>();
    private Map<String, GatewayStatus> gatewayMap = new HashMap<>();

    @Autowired
    public GatewayService(List<Gateway> gateways) {
        if (Objects.isNull(gateways)) {
            throw new IllegalStateException("No gateways found, spring initialization failed.");
        }
        this.gateways = Collections.unmodifiableList(gateways);
        initialize();
    }

    /**
     * Get the transaction id from the raw request
     * <p>
     * The TXNID key can be anything, as this is gateway specific,
     * *  ex., txnid, vpc_txnid etc,
     * check all payment gateway specific keys for txnid and returns txnid
     *
     * @param params Request parameters
     * @return Transaction id
     */
    public Optional<String> getTxnId(Map<String, String> params) {

        Map<String, String> caseInsensitiveMap = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        caseInsensitiveMap.putAll(params);
        for (String txnId : txnIdsKeySet) {
            if (caseInsensitiveMap.containsKey(txnId))
                return Optional.of(caseInsensitiveMap.get(txnId));
        }

        return Optional.empty();
    }


    /**
     * Returns the active payment gateways
     *
     * @return list of active gateways that can be used for payments
     */
    public Set<String> getActiveGateways() {
        return gatewayMap.keySet();
    }

    /**
     * Returns the redirectURI from the requested gateway if exists
     * else throws CustomException
     *
     * @param transaction Txn for which payment should be initiated
     * @return Redirect URI to the gateway
     */
    URI initiateTxn(Transaction transaction) {
        if (!isGatewayActive(transaction.getGateway()))
            throw new CustomException("INVALID_PAYMENT_GATEWAY", "Invalid or inactive payment gateway provided");

        Gateway gateway = getGateway(transaction.getGateway());
        return gateway.generateRedirectURI(transaction);
    }

    /**
     * Fetch the live transaction status from the gateway
     *
     * @param currentStatus Current transaction details
     * @param params        Response params sent by the gateway
     * @return Updated live transaction status
     */
    Transaction getLiveStatus(Transaction currentStatus, Map<String, String> params) {
        Gateway gateway = getGateway(currentStatus.getGateway());
        return gateway.fetchStatus(currentStatus, params);
    }


    public boolean isGatewayActive(String gateway) {
        String key = normalizeGatewayKey(gateway);
        return gatewayMap.containsKey(key) && gatewayMap.get(key).isActive();
    }

    private Gateway getGateway(String gateway) {
        return gatewayMap.get(normalizeGatewayKey(gateway)).getGateway();
    }

    private static String normalizeGatewayKey(String gateway) {
        return gateway == null ? null : gateway.toUpperCase();
    }


    private void initialize() {
        if (Objects.isNull(gateways)) {
            throw new IllegalStateException("No gateways found, spring initialization failed.");
        }
        // Try getting txnid from request param that was set by pg in callback
        txnIdsKeySet.add(PgConstants.PG_TXN_IN_LABEL);

        if (!gateways.isEmpty() && gatewayMap.isEmpty())
            gateways.forEach(gateway -> {
                gatewayMap.put(gateway.gatewayName().toUpperCase(), new GatewayStatus(gateway, gateway.isActive()));
                txnIdsKeySet.add(gateway.transactionIdKeyInResponse());
            });

        gatewayMap = Collections.unmodifiableMap(gatewayMap);
        txnIdsKeySet = Collections.unmodifiableSet(txnIdsKeySet);

        log.info(gatewayMap.toString());
        log.info(txnIdsKeySet.toString());
    }

	public Refund initiateRefund(Refund refundTxn) {
		 if (!isGatewayActive(refundTxn.getGateway()))
	            throw new CustomException("INVALID_PAYMENT_GATEWAY", "Invalid or inactive payment gateway provided");
		 Gateway gateway = getGateway(refundTxn.getGateway());
		 return gateway.initiateRefund(refundTxn);
		
	}

	public Refund getRefundLiveStatus(Refund currentRefund) {
		Gateway gateway = getGateway(currentRefund.getGateway());
        return gateway.fetchRefundStatus(currentRefund);
	}


}