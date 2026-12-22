package org.upyog.tp.service;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.upyog.tp.config.TreePruningConfiguration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TpBackfillServiceTest {

    @Test
    void runBackfillBatch_whenCitizenCaller_throwsUnauthorized() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setBackfillEnabled(true);
        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder().uuid("c-1").type("CITIZEN").build())
                .build();

        TpBackfillService service = new TpBackfillService(config, null, null);
        CustomException ex = assertThrows(CustomException.class,
                () -> service.runBackfillBatch(requestInfo, null, 50));
        assertEquals("UNAUTHORIZED", ex.getCode());
    }

    @Test
    void runBackfillBatch_whenDisabled_throwsCustomException() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setBackfillEnabled(false);
        RequestInfo requestInfo = RequestInfo.builder()
                .userInfo(User.builder().uuid("e-1").type("EMPLOYEE").build())
                .build();

        TpBackfillService service = new TpBackfillService(config, null, null);
        CustomException ex = assertThrows(CustomException.class,
                () -> service.runBackfillBatch(requestInfo, null, 50));
        assertEquals("BACKFILL_DISABLED", ex.getCode());
    }
}
