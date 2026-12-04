import React, { useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { EmployeeModuleCard, PropertyHouse } from "@nudmcdgnpm/digit-ui-react-components";

/**
 * Employee dashboard module card renderer for Property Tax (`PT`).
 *
 * Renders the main Property Tax card for authorized PT employees, and additionally renders
 * the `NDC_FOR_PT` card (with live `PT-VERIFICATION` pending counts) when the user also
 * holds the `NDC_PT_VERIFIER` role.
 *
 * @returns {JSX.Element|null} Rendered module card(s), or `null` when the user lacks PT access.
 */
const PTCard = () => {
  const { t } = useTranslation();
  const tenantId = Digit.ULBService.getCurrentTenantId();
  const hasPtAccess = Digit.Utils.ptAccess();
  const hasNdcPtRole = Digit.UserService.hasAccess(["NDC_PT_VERIFIER"]) || false;

  const [total, setTotal] = useState("-");
  const { data, isLoading, isFetching, isSuccess } = Digit.Hooks.useNewInboxGeneral({
    tenantId,
    ModuleCode: "PT",
    filters: { limit: 10, offset: 0, services: ["PT.CREATE", "PT.MUTATION", "PT.UPDATE"] },
    config: {
      select: (data) => {
        return {totalCount:data?.totalCount,nearingSlaCount:data?.nearingSlaCount} || "-";
      },
      enabled: hasPtAccess,
    },
  });

  const ndcPtInboxFilters = useMemo(
    () => ({
      filterForm: {
        moduleName: "NDC",
        applicationStatus: ["PT-VERIFICATION"],
        locality: [],
        assignee: "ASSIGNED_TO_ALL",
      },
      searchForm: {},
      tableForm: {
        limit: 10,
        offset: 0,
      },
    }),
    []
  );

  const {
    isLoading: isNdcPtLoading,
    data: { totalCount: ndcPtTotalCount, nearingSlaCount: ndcPtNearingSlaCount } = {},
  } = Digit.Hooks.ndc.useInbox({
    tenantId,
    filters: ndcPtInboxFilters,
    config: {
      enabled: Boolean(hasPtAccess && hasNdcPtRole),
    },
  });

  useEffect(() => {
    if (!isFetching && isSuccess) setTotal(data);
  }, [isFetching]);

  if (!hasPtAccess) {
    return null;
  }
  const links=[
    {
      count: isLoading ? "-" : total?.totalCount,
      label: t("ES_COMMON_INBOX"),
      link: `/upyog-ui/employee/pt/inbox`,
    },
    {
      label: t("ES_TITLE_NEW_REGISTRATION"),
      link: `/upyog-ui/employee/pt/new-application`,
      role: "PT_CEMP"
    },
    {
      label: t("SEARCH_PROPERTY"),
      link: `/upyog-ui/employee/pt/search`,
    },
    {
      label: t("ES_COMMON_APPLICATION_SEARCH"),
      link: `/upyog-ui/employee/pt/application-search`,
    },
  ]
  const PT_CEMP = Digit.UserService.hasAccess(["PT_CEMP"]) || false;
  const propsForModuleCard = {
    Icon: <PropertyHouse />,
    moduleName: t("ES_TITLE_PROPERTY_TAX"),
    kpis: [
      {
        count: total?.totalCount,
        label: t("ES_TITLE_INBOX"),
        link: `/upyog-ui/employee/pt/inbox`,
      },
      {
        
        count: total?.nearingSlaCount,
        label: t("TOTAL_NEARING_SLA"),
        link: `/upyog-ui/employee/pt/inbox`,
      }
    ],
    links:links.filter(link=>!link?.role||PT_CEMP),
  };

  const ndcForPtTitle = t("NDC_FOR_PT") !== "NDC_FOR_PT" ? t("NDC_FOR_PT") : "NDC_FOR_PT";
  const propsForNdcPtCard = {
    Icon: <PropertyHouse />,
    moduleName: ndcForPtTitle,
    moduleCode: "NDC",
    kpis: [
      {
        count: isNdcPtLoading ? "-" : ndcPtTotalCount ?? 0,
        label: t("ES_TITLE_INBOX"),
        link: `/upyog-ui/employee/ndc/pt-inbox`,
      },
      {
        count: isNdcPtLoading ? "-" : ndcPtNearingSlaCount ?? 0,
        label: t("TOTAL_NEARING_SLA"),
        link: `/upyog-ui/employee/ndc/pt-inbox`,
      },
    ],
    links: [
      {
        count: isNdcPtLoading ? "-" : ndcPtTotalCount ?? 0,
        label: t("ES_COMMON_INBOX"),
        link: `/upyog-ui/employee/ndc/pt-inbox`,
      },
    ],
  };

  return (
    <>
      <EmployeeModuleCard {...propsForModuleCard} />
      {hasNdcPtRole && <EmployeeModuleCard {...propsForNdcPtCard} />}
    </>
  );
};

export default PTCard;
