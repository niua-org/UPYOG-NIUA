package org.egov.infra.indexer.consumer;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.egov.infra.indexer.custom.pt.PTCustomDecorator;
import org.egov.infra.indexer.custom.pt.PropertyRequest;
import org.egov.infra.indexer.service.IndexerService;
import org.egov.infra.indexer.util.IndexerUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.listener.MessageListener;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class PTCustomIndexMessageListener implements MessageListener<String, String> {

	private final IndexerService indexerService;

	private final IndexerUtils indexerUtils;

	private final PTCustomDecorator ptCustomDecorator;

	@Value("${egov.indexer.pt.update.topic.name}")
	private String ptUpdateTopic;

	
    public PTCustomIndexMessageListener(IndexerService indexerService, IndexerUtils indexerUtils, PTCustomDecorator ptCustomDecorator) {
		this.indexerService = indexerService;
		this.indexerUtils = indexerUtils;
		this.ptCustomDecorator = ptCustomDecorator;
    }

	@Override
	/**
	 * Messages listener which acts as consumer. This message listener is injected
	 * inside a kafkaContainer. This consumer is a start point to the following
	 * index jobs: 1. Re-index 2. Legacy Index 3. PGR custom index 4. PT custom
	 * index 5. Core indexing
	 */
	public void onMessage(ConsumerRecord<String, String> data) {
		ObjectMapper mapper = indexerUtils.getObjectMapper();
		try {
			PropertyRequest propertyRequest = mapper.readValue(data.value(), PropertyRequest.class);
			if (data.topic().equals(ptUpdateTopic))
				propertyRequest = ptCustomDecorator.dataTransformForPTUpdate(propertyRequest);
			propertyRequest.setProperties(ptCustomDecorator.transformData(propertyRequest.getProperties()));
			indexerService.esIndexer(data.topic(), mapper.writeValueAsString(propertyRequest));
		} catch (Exception e) {
			log.error("Couldn't parse ptindex request: ", e);
		}
	}

}
