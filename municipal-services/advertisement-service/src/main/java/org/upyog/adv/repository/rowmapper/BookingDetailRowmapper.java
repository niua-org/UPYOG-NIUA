package org.upyog.adv.repository.rowmapper;


import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import java.util.Map;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Component;
import org.upyog.adv.util.BookingUtil;
import org.upyog.adv.web.models.BookingDetail;

import lombok.extern.slf4j.Slf4j;

@SuppressWarnings("java:S2638")
@Component
@Slf4j
/**
 * Maps {@code eg_adv_booking_detail} result sets into {@link BookingDetail} instances.
 */
@Slf4j
public class BookingDetailRowmapper implements ResultSetExtractor<List<BookingDetail>> {

	private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

	@Override
	public List<BookingDetail> extractData(ResultSet rs) throws SQLException, DataAccessException {
		log.info("Fetched booking details sizhgvghjyh : " + rs);
		Map<String, BookingDetail> bookingDetailMap = new LinkedHashMap<>();
		List<BookingDetail> bookingDetails = new ArrayList<>();
		while (rs.next()) {
			String bookingId = rs.getString("booking_id");
			String bookingNo = rs.getString("booking_no");
			String tenantId = rs.getString("tenant_id");
			BookingDetail currentBooking = bookingDetailMap.get(bookingId);
			if (currentBooking == null) {
				currentBooking = BookingDetail.builder().bookingId(bookingId).bookingNo(bookingNo)
						.applicationDate(rs.getLong("application_date"))
						.tenantId(tenantId)
						.bookingStatus(rs.getString("booking_status"))
						.paymentDate(rs.getLong("payment_date"))
						.receiptNo(rs.getString("receipt_no"))
						.permissionLetterFilestoreId(rs.getString("permission_letter_filestore_id"))
						.paymentReceiptFilestoreId(rs.getString("payment_receipt_filestore_id"))
						.userUuid(rs.getString("user_uuid"))
						.addressId(rs.getObject("address_id", Long.class))
						.createdByType(rs.getString("created_by_type"))
						.alternateMobileNo(rs.getString("alternate_mobile_no"))
						.additionalInfo(parseAdditionalInfo(bookingId, rs.getString("additional_info")))
						.auditDetails(BookingUtil.getAuditDetails(rs))
						.build();

				bookingDetailMap.put(bookingId, currentBooking);
			}

		}
		bookingDetails.addAll(bookingDetailMap.values());
		return bookingDetails;

	}

	/**
	 * Parses the {@code additional_info} JSONB string into a map, logging a warning on failure.
	 */
	@SuppressWarnings("unchecked")
	private Map<String, Object> parseAdditionalInfo(String bookingId, String json) {
		if (json == null || json.isBlank()) {
			return null;
		}
		try {
			return OBJECT_MAPPER.readValue(json, Map.class);
		} catch (Exception e) {
			log.warn("Failed to parse additional_info for bookingId={}", bookingId, e);
			return null;
		}
	}

}
