package org.egov.nationaldashboardingest.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.File;
import java.io.FileWriter;

import static org.junit.jupiter.api.Assertions.*;

class DelimitedStreamingBatchReaderBranchTest {

    private DelimitedStreamingBatchReader reader;

    @BeforeEach
    void setUp() {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setBatchSize(1);
        reader = new DelimitedStreamingBatchReader(new ObjectMapper(), props);
    }

    @Test
    void coversHeaderVariantsAndRowParsingBranches() throws Exception {
        File blank = File.createTempFile("blank-mid", ".csv");
        try (FileWriter w = new FileWriter(blank)) {
            w.write("date,module,state,ulb,ward,region,v\n");
            w.write("01-01-2024,PT,S,U,W,R,1\n\n");
            w.write(",PT,S,U,W,R,2\n");
        }
        assertEquals(1, reader.processDelimitedFileInBatches(blank, ",", list -> {}));

        File shortTokens = File.createTempFile("short", ".csv");
        try (FileWriter w = new FileWriter(shortTokens)) {
            w.write("date,module,state,ulb,ward,region,extra\n");
            w.write("01-01-2024,PT\n");
        }
        assertEquals(1, reader.processDelimitedFileInBatches(shortTokens, ",", list -> {}));

        File uuidHeader = File.createTempFile("useruuid", ".csv");
        try (FileWriter w = new FileWriter(uuidHeader)) {
            w.write("date,module,state,ulb,useruuid,region,v\n");
            w.write("01-01-2024,PT,S,U,uuid-1,R,3\n");
        }
        assertEquals(1, reader.processDelimitedFileInBatches(uuidHeader, ",", list -> {}));

        File buckets = File.createTempFile("bucket", ".csv");
        try (FileWriter w = new FileWriter(buckets)) {
            w.write("date,module,state,ulb,ward,region,m.rate\n");
            w.write("01-01-2024,PT,S,U,W,R,\n");
            w.write("02-01-2024,PT,S,U,W,R,5\n");
        }
        assertEquals(2, reader.processDelimitedFileInBatches(buckets, ",", list -> {}));

        File boolVal = File.createTempFile("bool", ".csv");
        try (FileWriter w = new FileWriter(boolVal)) {
            w.write("date,module,state,ulb,ward,region,flag\n");
            w.write("01-01-2024,PT,S,U,W,R,true\n");
        }
        assertEquals(1, reader.processDelimitedFileInBatches(boolVal, ",", list -> {}));

        assertEquals(Long.valueOf(9223372036854775807L),
                ReflectionTestUtils.invokeMethod(reader, "parseValue", "9223372036854775807"));
        assertEquals("text-value", ReflectionTestUtils.invokeMethod(reader, "parseValue", "text-value"));

        blank.delete();
        shortTokens.delete();
        uuidHeader.delete();
        buckets.delete();
        boolVal.delete();
    }
}