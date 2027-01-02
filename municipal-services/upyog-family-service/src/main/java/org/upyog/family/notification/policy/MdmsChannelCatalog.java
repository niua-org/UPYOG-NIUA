package org.upyog.family.notification.policy;

import com.jayway.jsonpath.JsonPath;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.mdms.model.MasterDetail;
import org.egov.mdms.model.MdmsCriteria;
import org.egov.mdms.model.MdmsCriteriaReq;
import org.egov.mdms.model.ModuleDetail;
import org.springframework.stereotype.Component;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationChannelType;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.persistence.repository.ServiceRequestRepository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reads {@code Channel.channelList} from MDMS v1 to decide SMS, email, and user-event delivery per workflow action.
 */
@Component
@Slf4j
public class MdmsChannelCatalog {

    private final ServiceRequestRepository serviceRequestRepository;
    private final NotificationSettings settings;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    /**
     * @param serviceRequestRepository HTTP client for MDMS search
     * @param settings                 notification configuration
     */
    public MdmsChannelCatalog(ServiceRequestRepository serviceRequestRepository, NotificationSettings settings) {
        this.serviceRequestRepository = serviceRequestRepository;
        this.settings = settings;
    }

    /**
     * @param context transition whose module, action, and business service are matched to MDMS rows
     * @return selection describing whether the master and module were found
     */
    public ChannelSelection select(NotificationContext context) {
        if (context == null || StringUtils.isBlank(context.getTenantId())) {
            return ChannelSelection.unavailable();
        }
        java.util.Optional<List<Map<String, Object>>> maybeRows = rowsFor(context);
        if (maybeRows.isEmpty()) {
            return ChannelSelection.unavailable();
        }
        List<Map<String, Object>> rows = maybeRows.get();
        if (rows.isEmpty()) {
            return ChannelSelection.moduleAbsent();
        }

        String moduleCode = context.getModuleCode();
        String action = context.getAction();
        String businessService = context.getBusinessService();
        boolean moduleSeen = false;
        Set<NotificationChannelType> channels = EnumSet.noneOf(NotificationChannelType.class);

        for (Map<String, Object> row : rows) {
            if (matchesModule(row, moduleCode)) {
                moduleSeen = true;
                if (equalsIgnoreCase(action, stringValue(row.get("action")))
                        && matchesBusinessService(row, businessService)) {
                    channels.addAll(parseChannels(row.get("channelNames")));
                }
            }
        }

        if (!moduleSeen) {
            return ChannelSelection.moduleAbsent();
        }
        return ChannelSelection.selected(channels);
    }

    /**
     * Intersects configuration-enabled channels with an MDMS selection.
     * When the master or the module is missing and fallback is allowed, configuration wins.
     * When the module is configured but the action is absent, no channel is sent.
     *
     * @param configured       channels enabled in application configuration
     * @param selection        MDMS selection for the action
     * @param fallbackToConfig whether to use configuration when MDMS is unavailable
     * @return channels that may fire
     */
    public static Set<NotificationChannelType> combine(Set<NotificationChannelType> configured,
                                                       ChannelSelection selection,
                                                       boolean fallbackToConfig) {
        Set<NotificationChannelType> enabled = copyChannelSet(configured);
        if (selection == null || !selection.isMasterAvailable() || !selection.isModuleConfigured()) {
            return fallbackToConfig ? enabled : EnumSet.noneOf(NotificationChannelType.class);
        }
        EnumSet<NotificationChannelType> allowed = EnumSet.noneOf(NotificationChannelType.class);
        for (NotificationChannelType type : NotificationChannelType.values()) {
            if (enabled.contains(type) && selection.getChannels().contains(type)) {
                allowed.add(type);
            }
        }
        return allowed;
    }

    private static Set<NotificationChannelType> copyChannelSet(Set<NotificationChannelType> configured) {
        if (configured == null || configured.isEmpty()) {
            return EnumSet.noneOf(NotificationChannelType.class);
        }
        if (configured instanceof EnumSet<?>) {
            @SuppressWarnings("unchecked")
            EnumSet<NotificationChannelType> enumSet = (EnumSet<NotificationChannelType>) configured;
            return EnumSet.copyOf(enumSet);
        }
        return EnumSet.copyOf(configured);
    }

    @SuppressWarnings("unchecked")
    private java.util.Optional<List<Map<String, Object>>> rowsFor(NotificationContext context) {
        String stateTenant = stateTenant(context.getTenantId());
        long ttl = settings.getMdmsCacheTtlMillis();
        CacheEntry cached = cache.get(stateTenant);
        if (cached != null && !cached.isExpired(ttl)) {
            return java.util.Optional.of(cached.rows);
        }

        if (StringUtils.isBlank(settings.getMdmsHost()) || StringUtils.isBlank(settings.getMdmsSearchPath())) {
            log.warn("{} MDMS host or search path is not configured", settings.resolvedLogTag());
            return java.util.Optional.empty();
        }

        String url = settings.getMdmsHost() + settings.getMdmsSearchPath();
        MdmsCriteriaReq request = mdmsRequest(context.getRequestInfo(), stateTenant);
        try {
            Object response = serviceRequestRepository.fetchResult(url, request);
            if (response == null) {
                return java.util.Optional.empty();
            }
            Object parsed = JsonPath.read(response, "$.MdmsRes." + settings.getMdmsChannelModule()
                    + "." + settings.getMdmsChannelMaster());
            List<Map<String, Object>> rows = new ArrayList<>();
            if (parsed instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        rows.add((Map<String, Object>) map);
                    }
                }
            }
            cache.put(stateTenant, new CacheEntry(rows, System.currentTimeMillis()));
            return java.util.Optional.of(rows);
        } catch (Exception ex) {
            log.warn("{} Unable to read Channel.channelList from MDMS for tenant {}: {}",
                    settings.resolvedLogTag(), stateTenant, ex.getMessage());
            return java.util.Optional.empty();
        }
    }

    private MdmsCriteriaReq mdmsRequest(RequestInfo requestInfo, String stateTenant) {
        MasterDetail masterDetail = MasterDetail.builder()
                .name(settings.getMdmsChannelMaster())
                .build();
        ModuleDetail moduleDetail = ModuleDetail.builder()
                .moduleName(settings.getMdmsChannelModule())
                .masterDetails(Collections.singletonList(masterDetail))
                .build();
        MdmsCriteria criteria = MdmsCriteria.builder()
                .tenantId(stateTenant)
                .moduleDetails(Collections.singletonList(moduleDetail))
                .build();
        return MdmsCriteriaReq.builder()
                .requestInfo(requestInfo != null ? requestInfo : new RequestInfo())
                .mdmsCriteria(criteria)
                .build();
    }

    private static boolean matchesModule(Map<String, Object> row, String moduleCode) {
        String module = firstText(row.get("module"), row.get("moduleName"));
        return equalsIgnoreCase(moduleCode, module);
    }

    private static boolean matchesBusinessService(Map<String, Object> row, String businessService) {
        String rowBusiness = stringValue(row.get("businessService"));
        if (StringUtils.isBlank(rowBusiness) || StringUtils.isBlank(businessService)) {
            return true;
        }
        return equalsIgnoreCase(businessService, rowBusiness);
    }

    private static Set<NotificationChannelType> parseChannels(Object raw) {
        Set<NotificationChannelType> channels = EnumSet.noneOf(NotificationChannelType.class);
        if (!(raw instanceof List<?> names)) {
            return channels;
        }
        for (Object name : names) {
            NotificationChannelType.fromName(stringValue(name)).ifPresent(channels::add);
        }
        return channels;
    }

    private static String firstText(Object primary, Object secondary) {
        String first = stringValue(primary);
        return StringUtils.isNotBlank(first) ? first : stringValue(secondary);
    }

    private static String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static boolean equalsIgnoreCase(String left, String right) {
        return left != null && right != null && left.equalsIgnoreCase(right);
    }

    static String stateTenant(String tenantId) {
        if (tenantId == null) {
            return null;
        }
        int dot = tenantId.indexOf('.');
        return dot < 0 ? tenantId : tenantId.substring(0, dot);
    }

    private static final class CacheEntry {
        private final List<Map<String, Object>> rows;
        private final long storedAt;

        private CacheEntry(List<Map<String, Object>> rows, long storedAt) {
            this.rows = rows;
            this.storedAt = storedAt;
        }

        private boolean isExpired(long ttlMillis) {
            return ttlMillis >= 0 && (System.currentTimeMillis() - storedAt) > ttlMillis;
        }
    }
}