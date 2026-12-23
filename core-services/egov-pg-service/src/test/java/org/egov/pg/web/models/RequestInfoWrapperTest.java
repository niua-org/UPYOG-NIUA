package org.egov.pg.web.models;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import static org.junit.Assert.*;
import org.egov.common.contract.request.RequestInfo;

@RunWith(MockitoJUnitRunner.class)
public class RequestInfoWrapperTest {

    @Test
    public void testInstantiation() {
        assertNotNull(new RequestInfoWrapper());
    }

}
