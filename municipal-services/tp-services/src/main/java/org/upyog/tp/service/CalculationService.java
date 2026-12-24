package org.upyog.tp.service;
import java.math.BigDecimal;
import java.util.List;

import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.upyog.tp.constant.TreePruningConstants;
import org.upyog.tp.util.MdmsUtil;
import org.upyog.tp.util.TreePruningUtil;
import org.upyog.tp.web.models.billing.CalculationType;

import lombok.extern.slf4j.Slf4j;
/**
 * Service responsible for calculating Tree Pruning fees and tax heads from MDMS configuration.
 */
@Slf4j
@Service
public class CalculationService {

    private final MdmsUtil mdmsUtil;

    /**
     * Constructs a {@link CalculationService} with the given MDMS utility.
     *
     * @param mdmsUtil the MDMS utility
     */
    public CalculationService(MdmsUtil mdmsUtil) {
        this.mdmsUtil = mdmsUtil;
    }

    /**
     * Fetches the fee calculation configuration from MDMS for the given tenant.
     *
     * @param requestInfo the incoming request info
     * @param tenantId    the tenant ID
     * @return the matching {@link CalculationType}
     */
    public CalculationType calculateFee(RequestInfo requestInfo, String tenantId) {
        List<CalculationType> calculationTypes = mdmsUtil.getCalculationType(requestInfo,TreePruningUtil.extractTenantId(tenantId),
                TreePruningConstants.MDMS_MODULE_NAME);

        if (calculationTypes.isEmpty()) {
            log.info("No calculationTypes found for Tree Pruning booking.");
            throw new CustomException(TreePruningConstants.FEE_NOT_FOUND, "Fee not found for application type: ");
        }

        log.info("calculationTypes for Tree Pruning booking : {}", calculationTypes);
        BigDecimal treePruningFee = calculationTypes.get(0).getAmount();
        calculationTypes.get(0).setAmount(treePruningFee);

        return calculationTypes.get(0);
    }
}
