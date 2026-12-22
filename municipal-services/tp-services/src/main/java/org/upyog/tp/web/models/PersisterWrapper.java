package org.upyog.tp.web.models;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * Model/DTO representing PersisterWrapper in the Tree Pruning Services module.
 */
@AllArgsConstructor
@Getter
@Setter
public class PersisterWrapper<T> {

	T treePruningBookingDetail;
}
