package org.egov.ptr.producer;

import org.egov.tracer.kafka.CustomKafkaTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

/** Publishes PET events to the configured Kafka topics. */
@Service("ptrProducer")
@Slf4j
public class Producer {

	@Autowired
	private CustomKafkaTemplate<String, Object> kafkaTemplate;

	/**
	 * Publishes an event to the supplied topic.
	 *
	 * @param topic destination Kafka topic
	 * @param value event payload
	 */
	public void push(String topic, Object value) {
		kafkaTemplate.send(topic, value);
	}
}
