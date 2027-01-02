package org.egov.id.service;

import java.sql.PreparedStatement;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.egov.id.config.PropertiesManager;
import org.egov.id.model.IdGenerationRequest;
import org.egov.id.model.IdGenerationResponse;
import org.egov.id.model.IdRequest;
import org.egov.id.model.IdResponse;
import org.egov.id.model.RequestInfo;
import org.egov.id.model.ResponseInfoFactory;
import org.egov.tracer.model.CustomException;
import org.springframework.dao.DataAccessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import lombok.extern.slf4j.Slf4j;

/**
 * Service for generating business IDs from configured format templates (MDMS or DB), including
 * sequence, date, city, and random placeholders.
 *
 * @author Pavan Kumar Kamma
 */
@Service
@Slf4j
public class IdGenerationService {

	private static final String ID_FORMAT_BY_NAME_AND_TENANT_QUERY = "SELECT format FROM id_generator WHERE idname=? and tenantid=?";
	private static final String ID_FORMAT_BY_NAME_QUERY = "SELECT format FROM id_generator WHERE idname=?";

	private static final int DEFAULT_COUNT = 1;
	private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\[(.*?)]");
	private static final Pattern RANDOM_LENGTH_PATTERN = Pattern.compile("\\{(.*?)}");
	/** Valid PostgreSQL identifier for sequence names coming from MDMS/DB format templates. */
	private static final Pattern SAFE_SEQUENCE_NAME = Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_]*$");
	private static final SecureRandom SECURE_RANDOM = new SecureRandom();

	private final PropertiesManager propertiesManager;
	private final ResponseInfoFactory responseInfoFactory;
	private final MdmsService mdmsService;
	private final JdbcTemplate jdbcTemplate;
	private final boolean idFormatFromMdms;
	private final boolean autoCreateNewSeq;
	private final Clock clock;

	@Autowired
	public IdGenerationService(PropertiesManager propertiesManager, ResponseInfoFactory responseInfoFactory,
			MdmsService mdmsService, JdbcTemplate jdbcTemplate,
			@Value("${idformat.from.mdms}") boolean idFormatFromMdms,
			@Value("${autocreate.new.seq}") boolean autoCreateNewSeq) {
		this(propertiesManager, responseInfoFactory, mdmsService, jdbcTemplate, idFormatFromMdms, autoCreateNewSeq,
				null);
	}

	IdGenerationService(PropertiesManager propertiesManager, ResponseInfoFactory responseInfoFactory,
			MdmsService mdmsService, JdbcTemplate jdbcTemplate, boolean idFormatFromMdms, boolean autoCreateNewSeq,
			Clock clock) {
		this.propertiesManager = propertiesManager;
		this.responseInfoFactory = responseInfoFactory;
		this.mdmsService = mdmsService;
		this.jdbcTemplate = jdbcTemplate;
		this.idFormatFromMdms = idFormatFromMdms;
		this.autoCreateNewSeq = autoCreateNewSeq;
		this.clock = clock != null ? clock : Clock.systemDefaultZone();
	}

	/**
	 * Generates one or more IDs for each {@link IdRequest} in the payload.
	 *
	 * @param idGenerationRequest request wrapper with {@link RequestInfo} and id requests
	 * @return generated ids and response metadata
	 */
	public IdGenerationResponse generateIdResponse(IdGenerationRequest idGenerationRequest) {
		RequestInfo requestInfo = idGenerationRequest.getRequestInfo();
		List<IdRequest> idRequests = idGenerationRequest.getIdRequests();
		List<IdResponse> idResponses = new LinkedList<>();

		IdGenerationResponse idGenerationResponse = new IdGenerationResponse();

		for (IdRequest idRequest : idRequests) {
			List<String> generatedIds = generateIdFromIdRequest(idRequest, requestInfo);
			for (String generatedId : generatedIds) {
				IdResponse idResponse = new IdResponse();
				idResponse.setId(generatedId);
				idResponses.add(idResponse);
			}
			idGenerationResponse.setIdResponses(idResponses);
		}
		idGenerationResponse.setResponseInfo(responseInfoFactory.createResponseInfoFromRequestInfo(requestInfo, true));
		return idGenerationResponse;
	}

	/**
	 * Resolves the id format (when {@code idName} is present) and returns formatted ids.
	 *
	 * @param idRequest   id generation input
	 * @param requestInfo API request metadata
	 * @return list of formatted id strings
	 */
	private List<String> generateIdFromIdRequest(IdRequest idRequest, RequestInfo requestInfo) {
		boolean autoCreateNewSeqFlag = false;
		if (StringUtils.hasText(idRequest.getIdName())) {
			String idFormat = getIdFormatFinal(idRequest, requestInfo);
			if (StringUtils.hasText(idFormat)) {
				idRequest.setFormat(idFormat);
				autoCreateNewSeqFlag = true;
			}
		}

		if (!StringUtils.hasText(idRequest.getFormat())) {
			throw new CustomException("ID_NOT_FOUND",
					"No Format is available in the MDMS for the given name and tenant");
		}

		return getFormattedId(idRequest, requestInfo, autoCreateNewSeqFlag);
	}

	/**
	 * Loads the id format from MDMS or DB depending on configuration.
	 *
	 * @param idRequest   id generation input
	 * @param requestInfo API request metadata
	 * @return resolved format string, or null when not found
	 */
	private String getIdFormatFinal(IdRequest idRequest, RequestInfo requestInfo) {
		String idFormat = null;
		try {
			idFormat = loadIdFormat(idRequest, requestInfo);
		} catch (CustomException ex) {
			throw ex;
		} catch (IllegalStateException ex) {
			handleIdFormatResolveException(ex, idFormat);
		}
		try {
			afterIdFormatLoaded(requestInfo, idRequest, idFormat);
		} catch (IllegalStateException ex) {
			handleIdFormatResolveException(ex, idFormat);
		}
		return idFormat;
	}

	/**
	 * Loads id format from MDMS or DB depending on {@code idformat.from.mdms}.
	 */
	String loadIdFormat(IdRequest idRequest, RequestInfo requestInfo) {
		if (idFormatFromMdms) {
			return mdmsService.getIdFormat(requestInfo, idRequest);
		}
		return getIdFormatfromDB(idRequest);
	}

	/**
	 * Hook after format resolution succeeds (no-op in production).
	 */
	void afterIdFormatLoaded(RequestInfo requestInfo, IdRequest idRequest, String idFormat) {
		// extension point kept empty for production; exercised in unit tests
	}

	/**
	 * Handles errors after a partial format result; throws when format is still blank.
	 */
	void handleIdFormatResolveException(IllegalStateException ex, String resolvedFormat) {
		if (!StringUtils.hasText(resolvedFormat)) {
			throw new CustomException("ID_NOT_FOUND",
					"No Format is available in the MDMS for the given name and tenant");
		}
		log.error("Format returned NULL from both MDMS and DB", ex);
	}

	/**
	 * Retrieves the id format from the {@code id_generator} table, with a fallback query by id name only.
	 *
	 * @param idRequest id generation input containing id name and tenant
	 * @return format from DB, or null when not found or on SQL error
	 */
	private String getIdFormatfromDB(IdRequest idRequest) {
		String idFormat = null;
		try {
			String idName = idRequest.getIdName();
			String tenantId = idRequest.getTenantId();

			String rs = jdbcTemplate.queryForObject(ID_FORMAT_BY_NAME_AND_TENANT_QUERY, String.class, idName, tenantId);
			if (StringUtils.hasText(rs)) {
				idFormat = rs;
			} else {
				rs = jdbcTemplate.queryForObject(ID_FORMAT_BY_NAME_QUERY, String.class, idName);
				if (StringUtils.hasText(rs)) {
					idFormat = rs;
				}
			}
		} catch (Exception ex) {
			log.error("SQL error while trying to retrive format from DB", ex);
		}
		return idFormat;
	}

	/**
	 * Builds formatted ids from a template by resolving placeholders (seq, fy, cy, city, random).
	 *
	 * @param idRequest            id generation input
	 * @param requestInfo          API request metadata
	 * @param autoCreateNewSeqFlag whether missing DB sequences may be auto-created for named formats
	 * @return list of formatted id strings (size = requested count)
	 */
	private List<String> getFormattedId(IdRequest idRequest, RequestInfo requestInfo, boolean autoCreateNewSeqFlag) {
		String idFormat = applyTenantPlaceholders(idRequest);
		List<String> matchList = extractPlaceholders(idFormat);
		Integer count = getCount(idRequest);
		FormatBuildContext context = new FormatBuildContext();
		String idFormatTemplate = idFormat;
		List<String> idFormatList = new LinkedList<>();

		for (int i = 0; i < count; i++) {
			idFormat = idFormatTemplate;
			for (String attributeName : matchList) {
				idFormat = resolvePlaceholder(idFormat, attributeName, context, requestInfo, idRequest,
						autoCreateNewSeqFlag, i);
			}
			idFormatList.add(idFormat);
		}
		return idFormatList;
	}

	/** Mutable placeholder state reused while formatting multiple ids from one template. */
	private static final class FormatBuildContext {
		private final HashMap<String, List<String>> sequences = new HashMap<>();
		private String cityName;
	}

	/** Replaces {@code [tenantid]} / {@code [tenant_id]} tokens before other placeholders run. */
	private String applyTenantPlaceholders(IdRequest idRequest) {
		String idFormat = idRequest.getFormat();
		try {
			if (StringUtils.hasText(idFormat.trim()) && StringUtils.hasText(idRequest.getTenantId())) {
				idFormat = idFormat.replace("[tenantid]", idRequest.getTenantId());
				idFormat = idFormat.replace("[tenant_id]", idRequest.getTenantId().replace(".", "_"));
				idFormat = idFormat.replace("[TENANT_ID]", idRequest.getTenantId().replace(".", "_").toUpperCase());
			}
		} catch (Exception ex) {
			if (!StringUtils.hasText(idFormat)) {
				throw new CustomException("IDGEN_FORMAT_ERROR", "Blank format is not allowed");
			}
		}
		return idFormat;
	}

	/** Collects placeholder names inside {@code [...]} from the format string. */
	private static List<String> extractPlaceholders(String idFormat) {
		List<String> matchList = new ArrayList<>();
		Matcher regExpMatcher = PLACEHOLDER_PATTERN.matcher(idFormat);
		while (regExpMatcher.find()) {
			matchList.add(regExpMatcher.group(1));
		}
		return matchList;
	}

	/** Resolves one placeholder token (seq / fy / cy / city / random) in the format string. */
	private String resolvePlaceholder(String idFormat, String attributeName, FormatBuildContext context,
			RequestInfo requestInfo, IdRequest idRequest, boolean autoCreateNewSeqFlag, int index) {
		String token = "[" + attributeName + "]";
		if (attributeName.length() >= 3 && attributeName.substring(0, 3).equalsIgnoreCase("seq")) {
			if (!context.sequences.containsKey(attributeName)) {
				context.sequences.put(attributeName,
						generateSequenceNumber(attributeName, idRequest, autoCreateNewSeqFlag));
			}
			return idFormat.replace(token, context.sequences.get(attributeName).get(index));
		}
		if (attributeName.length() >= 2 && attributeName.substring(0, 2).equalsIgnoreCase("fy")) {
			return idFormat.replace(token, generateFinancialYearDateFormat(attributeName));
		}
		if (attributeName.length() >= 2 && attributeName.substring(0, 2).equalsIgnoreCase("cy")) {
			return idFormat.replace(token, generateCurrentYearDateFormat(attributeName));
		}
		if (attributeName.length() >= 4 && attributeName.substring(0, 4).equalsIgnoreCase("city")) {
			if (context.cityName == null) {
				context.cityName = mdmsService.getCity(requestInfo, idRequest);
			}
			return idFormat.replace(token, context.cityName);
		}
		return idFormat.replace(token, generateRandomText(attributeName));
	}

	/**
	 * Generates the current financial year string from a placeholder pattern (e.g. {@code fy:yyyy-yy}).
	 *
	 * @param financialYearFormat placeholder attribute including pattern after {@code :}
	 * @return financial year string
	 */
	private String generateFinancialYearDateFormat(String financialYearFormat) {
		try {
			ZonedDateTime now = ZonedDateTime.now(clock);
			financialYearFormat = financialYearFormat.substring(financialYearFormat.indexOf(':') + 1).trim();
			String[] financialYearPatternArray = financialYearFormat.split("-");
			int month = now.getMonthValue();
			int preYear = 0;
			int postYear = 0;

			for (String yearPattern : financialYearPatternArray) {
				DateTimeFormatter formatter = DateTimeFormatter.ofPattern(yearPattern.trim());
				String formattedYear = now.format(formatter);

				if (financialYearPatternArray[0].equals(yearPattern)) {
					if (month > 3) {
						preYear = Integer.parseInt(formattedYear);
					} else {
						preYear = Integer.parseInt(formattedYear) - 1;
					}
				} else if (month > 3) {
					postYear = Integer.parseInt(formattedYear) + 1;
				} else {
					postYear = Integer.parseInt(formattedYear);
				}
			}
			return preYear + "-" + postYear;
		} catch (Exception e) {
			throw new CustomException("INVALID_FORMAT",
					"Error while generating financial year in provided format. Given format invalid.");
		}
	}

	/**
	 * Generates the current calendar year/date string from a placeholder pattern (e.g. {@code cy:yyyy}).
	 *
	 * @param dateFormat placeholder attribute including pattern after {@code :}
	 * @return formatted date/year string
	 */
	private String generateCurrentYearDateFormat(String dateFormat) {
		try {
			ZonedDateTime now = ZonedDateTime.now(clock.withZone(resolveTimeZone()));
			dateFormat = dateFormat.trim();
			dateFormat = dateFormat.substring(dateFormat.indexOf(':') + 1).trim();
			DateTimeFormatter formatter = DateTimeFormatter.ofPattern(dateFormat.trim());
			return now.format(formatter);
		} catch (Exception e) {
			throw new CustomException("INVALID_FORMAT",
					"Error while generating current year in provided format. Given format invalid.");
		}
	}

	private ZoneId resolveTimeZone() {
		return TimeZone.getTimeZone(propertiesManager.getTimeZone()).toZoneId();
	}

	/**
	 * Generates random alphabetic text for a format token, optionally with length {@code {n}} in the regex.
	 *
	 * @param regex format token / regex descriptor
	 * @return random text of configured length
	 */
	private String generateRandomText(String regex) {
		int length = 2;
		try {
			Pattern.compile(regex);
		} catch (Exception e) {
			throw new CustomException("INVALID_REGEX", "Random text could not be generated. Invalid regex provided.");
		}
		Matcher matcher = RANDOM_LENGTH_PATTERN.matcher(regex);
		if (matcher.find()) {
			length = Integer.parseInt(matcher.group(1));
		}
		StringBuilder stringBuilder = new StringBuilder();
		for (int i = 0; i < length; i++) {
			stringBuilder.append(SECURE_RANDOM.nextInt(25));
		}
		return stringBuilder.substring(0, length);
	}

	/**
	 * Returns the requested id count, defaulting to {@link #DEFAULT_COUNT} when unset.
	 *
	 * @param idRequest id generation input
	 * @return number of ids to generate
	 */
	private Integer getCount(IdRequest idRequest) {
		return idRequest.getCount() == null ? DEFAULT_COUNT : idRequest.getCount();
	}

	/**
	 * Creates a PostgreSQL sequence when auto-create is enabled and the sequence is missing.
	 *
	 * @param sequenceName sequence identifier used in format templates
	 */
	private void createSequenceInDb(String sequenceName) {
		String safeName = requireSafeSequenceName(sequenceName);
		try {
			jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
				try (PreparedStatement statement = connection.prepareStatement(
						"DO $idgen$ BEGIN EXECUTE format('CREATE SEQUENCE %I', ?); END $idgen$")) {
					statement.setString(1, safeName);
					statement.execute();
				}
				return null;
			});
		} catch (DataAccessException ex) {
			log.error("Error creating new sequence", ex);
		}
	}

	/**
	 * Fetches formatted sequence values from the database, with optional auto-creation on missing sequences.
	 *
	 * @param sequenceName         sequence identifier from the format template
	 * @param idRequest            id generation input (count drives batch size)
	 * @param autoCreateNewSeqFlag whether this named format allows sequence auto-creation
	 * @return zero-padded sequence values
	 */
	private List<String> generateSequenceNumber(String sequenceName, IdRequest idRequest, boolean autoCreateNewSeqFlag) {
		Integer count = getCount(idRequest);
		List<String> sequenceList = fetchRawSequenceValues(sequenceName, autoCreateNewSeqFlag, count);
		return padSequenceValues(sequenceList);
	}

	private List<String> fetchRawSequenceValues(String sequenceName, boolean autoCreateNewSeqFlag, int count) {
		String safeName = requireSafeSequenceName(sequenceName);
		String sequenceSql = "SELECT nextval(?::regclass) FROM GENERATE_SERIES(1,?)";
		try {
			return jdbcTemplate.queryForList(sequenceSql, String.class, safeName, count);
		} catch (BadSqlGrammarException ex) {
			return recoverSequenceValuesOnMissingRelation(safeName, autoCreateNewSeqFlag, sequenceSql, count, ex);
		} catch (CustomException ex) {
			throw ex;
		} catch (DataAccessException ex) {
			log.error("Error retrieving seq number from DB", ex);
			throw new CustomException("SEQ_NUMBER_ERROR", "Error retrieving seq number from existing seq in DB");
		}
	}

	private List<String> recoverSequenceValuesOnMissingRelation(String safeSequenceName, boolean autoCreateNewSeqFlag,
			String sequenceSql, int count, BadSqlGrammarException ex) {
		if (!"42P01".equals(ex.getSQLException().getSQLState())) {
			throw new CustomException("SEQ_NUMBER_ERROR", "Error in retrieving seq number from DB");
		}
		try {
			if (shouldAutoCreateMissingSequence(true, autoCreateNewSeqFlag, autoCreateNewSeq)) {
				createSequenceInDb(safeSequenceName);
				return jdbcTemplate.queryForList(sequenceSql, String.class, safeSequenceName, count);
			}
			if (isDisallowedMissingSequence(true, autoCreateNewSeqFlag)) {
				throw new CustomException("SEQ_DOES_NOT_EXIST", "auto creation of seq is not allowed in DB");
			}
			return List.of();
		} catch (CustomException e) {
			throw e;
		} catch (DataAccessException e) {
			throw new CustomException("ERROR_CREATING_SEQ", "Error occurred while auto creating seq in DB");
		}
	}

	private static List<String> padSequenceValues(List<String> sequenceList) {
		List<String> padded = new LinkedList<>();
		for (String seqId : sequenceList) {
			padded.add(String.format("%06d", Integer.parseInt(seqId)));
		}
		return padded;
	}

	private static boolean shouldAutoCreateMissingSequence(boolean sequenceEmpty, boolean autoCreateNewSeqFlag,
			boolean autoCreateNewSeqEnabled) {
		return sequenceEmpty && autoCreateNewSeqFlag && autoCreateNewSeqEnabled;
	}

	private static boolean isDisallowedMissingSequence(boolean sequenceEmpty, boolean autoCreateNewSeqFlag) {
		return sequenceEmpty && !autoCreateNewSeqFlag;
	}

	private static String requireSafeSequenceName(String sequenceName) {
		if (!StringUtils.hasText(sequenceName) || !SAFE_SEQUENCE_NAME.matcher(sequenceName).matches()) {
			throw new CustomException("SEQ_NUMBER_ERROR", "Invalid sequence name in id format");
		}
		return sequenceName;
	}

}