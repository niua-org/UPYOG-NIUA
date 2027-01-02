package org.egov.nationaldashboardingest.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.nationaldashboardingest.config.ApplicationProperties;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.FileWriter;

import static org.junit.jupiter.api.Assertions.*;

class DelimitedStreamingBatchReaderJacocoFinalTest {

    @Test
    void coversRemainingSwitchAndFilterBranches() throws Exception {
        ApplicationProperties props = NationalDashboardTestFixtures.minimalApplicationProperties();
        props.setBatchSize(100);
        DelimitedStreamingBatchReader reader = new DelimitedStreamingBatchReader(new ObjectMapper(), props);

        File f = File.createTempFile("switch-all", ".psv");
        try (FileWriter w = new FileWriter(f)) {
            w.write("date|module|state|ulb|ward|region|user.uuid|metrics_json|scalar|tax.usageCategory.A|extra\n");
            w.write("01-01-2024|PT|S|U|W|R|uuid-9||7|8|\n");
            w.write("01-01-2024|WS|S|U|W|R|uuid-9|{}|9|1|2\n");
            w.write("|PT|||||||||\n");
        }
        assertEquals(2, reader.processDelimitedFileInBatches(f, "|", list -> {}));

        File moduleOnly = File.createTempFile("module-only", ".csv");
        try (FileWriter w = new FileWriter(moduleOnly)) {
            w.write("date,module\n");
            w.write("01-01-2024,\n");
            w.write(",PT\n");
        }
        assertEquals(0, reader.processDelimitedFileInBatches(moduleOnly, ",", list -> {}));
        moduleOnly.delete();

        assertEquals(Integer.valueOf(100),
                org.springframework.test.util.ReflectionTestUtils.invokeMethod(reader, "parseValue", "100"));
        f.delete();

        File semi = File.createTempFile("semi", ".txt");
        try (FileWriter w = new FileWriter(semi)) {
            w.write("date;module\n");
            w.write("01-01-2024;PT\n");
        }
        assertEquals(1, reader.processDelimitedFileInBatches(semi, null, list -> {}));
        semi.delete();
    }
}