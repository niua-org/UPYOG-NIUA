package org.egov.infra.indexer.testutil;

import org.egov.infra.indexer.consumer.config.ReindexConsumerConfig;
import org.egov.infra.indexer.producer.IndexerProducer;
import org.egov.infra.indexer.util.IndexerUtils;
import org.springframework.web.client.RestTemplate;

import static org.mockito.Mockito.mock;

public final class IndexerUtilsTestSupport {

    private IndexerUtilsTestSupport() {
    }

    public static IndexerUtils create() {
        return new IndexerUtils(
                mock(RestTemplate.class),
                mock(ReindexConsumerConfig.class),
                mock(IndexerProducer.class));
    }
}