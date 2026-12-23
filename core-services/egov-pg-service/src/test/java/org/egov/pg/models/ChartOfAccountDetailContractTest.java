package org.egov.pg.models;

import org.junit.Test;
import static org.junit.Assert.*;

public class ChartOfAccountDetailContractTest {

    @Test
    public void coversAccessors() {
        ChartOfAccountDetailContract obj = new ChartOfAccountDetailContract();
        obj.getId();
        new ChartOfAccountDetailContract("12").getId();
    }
}
