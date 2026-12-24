package org.upyog.tp.web.models.events;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;

/**
 * Optional metadata attached to a user notification {@link Event} (such as organizer and validity).
 */
@Validated
@AllArgsConstructor
@EqualsAndHashCode
@Getter
@NoArgsConstructor
@Setter
@ToString
@Builder
public class EventDetails {

	private String id;

	private String eventId;

	private Long fromDate;

	private Long toDate;

	private BigDecimal latitude;

	private BigDecimal longitude;

	private String address;

	public boolean isEmpty(EventDetails details) {
		return null == details.getFromDate() || null == details.getToDate() || null == details.getLatitude()
				|| null == details.getLongitude();
	}

}
