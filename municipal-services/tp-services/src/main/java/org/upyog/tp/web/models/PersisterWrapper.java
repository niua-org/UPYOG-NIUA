package org.upyog.tp.web.models;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * Generic wrapper used by eGov persister to deserialize Kafka payloads.
 */
@AllArgsConstructor
@Getter
@Setter
public class PersisterWrapper<T> {

	T treePruningBookingDetail;
}
