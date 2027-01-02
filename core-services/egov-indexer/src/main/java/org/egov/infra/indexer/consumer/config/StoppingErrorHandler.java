package org.egov.infra.indexer.consumer.config;

import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.stereotype.Component;

@Component
public class StoppingErrorHandler implements CommonErrorHandler {

	private final KafkaListenerEndpointRegistry kafkaListenerEndpointRegistry;

	public StoppingErrorHandler(KafkaListenerEndpointRegistry kafkaListenerEndpointRegistry) {
		this.kafkaListenerEndpointRegistry = kafkaListenerEndpointRegistry;
	}

	KafkaListenerEndpointRegistry endpointRegistry() {
		return kafkaListenerEndpointRegistry;
	}

}