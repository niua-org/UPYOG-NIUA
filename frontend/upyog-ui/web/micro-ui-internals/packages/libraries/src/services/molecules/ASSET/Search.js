
import { ASSETService } from "../../elements/ASSET";

// it will convert timestamp to date object
const convertTimestampToDate = (timestamp) => {
  if (!timestamp) return "";
  const adjustedTimestamp = timestamp.toString().length === 13 ? timestamp / 1000 : timestamp;
  const date = new Date(adjustedTimestamp * 1000);
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
};

// Builds Asset Details rows from active MDMS fields (COMMON + parent category), skipping empty/N/A values
const getData = (res, combinedData) => {
  const extractValue = (key) => {
    if (key && typeof key === "object") {
      return key["code"];
    }
    return key;
  };

  const formJson = combinedData
    .filter((category) => category.assetParentCategory === res?.assetParentCategory || category.assetParentCategory === "COMMON")
    .map((category) => category.fields)
    .flat()
    .filter((field) => field.active === true);

  return formJson
    .map((row) => {
      const raw = res?.[row.name] ?? res?.additionalDetails?.[row.name];
      return { title: row.code, value: extractValue(raw) };
    })
    .filter((row) => hasValue(row.value));
};

// pick only real value (0 and false is valid, only empty/N/A hide)
const hasValue = (v) => v !== undefined && v !== null && v !== "" && v !== "N/A" && v !== "NA";

export const ASSETSearch = {
  all: async (tenantId, filters = {}) => {
    const response = await ASSETService.search({ tenantId, filters });
    return response;
  },

  application: async (tenantId, filters = {}) => {
    const response = await ASSETService.search({ tenantId, filters });
    return response.Assets[0];
  },
  RegistrationDetails: ({ Assets: response, combinedData, t, applicationDetails, maintenanceList, disposalList, getAssignAsset }) => {
    const formatDate = (epochTime) => {
      if (!epochTime) return '';
      const date = new Date(epochTime);
      return date.toLocaleDateString('en-GB', {
        day: '2-digit',
        month: '2-digit',
        year: 'numeric'
      }).replace(/\//g, '/');
    };
    const slotlistRows = applicationDetails?.DepreciationDetails?.map((row) => (
      [
        row.fromDate,
        row.toDate,
        row.depreciationValue,
        row.bookValue,
        row.rate,
        row.depreciationMethod,
        row.oldBookValue,
      ]
    )) || [];
    
    const maintenanceListRows = maintenanceList?.AssetMaintenance?.map((row) => (
      [
        convertTimestampToDate(row.assetMaintenanceDate),
        row.vendor,
        row.warrantyStatus,
        row.costOfMaintenance,
        row.maintenanceCycle,
        row.documents
        // {editButton: true, data: row}
      ]
    )) || [];

    const disposalListListRows = disposalList?.AssetDisposals?.map((row) => (
      [
        convertTimestampToDate(row.disposalDate),
        row.reasonForDisposal,
        row.glCode,
        row.assetDisposalStatus,
        row.currentAgeOfAsset
      ]
    )) || [];

    const assignListRows = getAssignAsset?.assetAssignments?.map((row) => (
      [
        row.assignedUserName,
        `${t("COMMON_MASTERS_DEPARTMENT_"+row.department)}`,
        `${t("COMMON_MASTERS_DESIGNATION_"+row.designation)}`,
        row.employeeCode,
        convertTimestampToDate(row.returnDate),
        convertTimestampToDate(row.assignedDate)
      ]
    )) || [];

    return [

      {
        title: "AST_COMMON_DETAILS",
        asSectionHeader: true,
        values: [
          { title: "AST_FINANCIAL_YEAR", value: response?.financialYear },
          { title: "AST_SOURCE_FINANCE", value: response?.sourceOfFinance },
          { title: "AST_APPLICATION_NUMBER", value: response?.applicationNo },
          { title: "AST_CATEGORY", value: response?.assetClassification },
          { title: "AST_PARENT_CATEGORY", value: response?.assetParentCategory },
          { title: "AST_SUB_CATEGORY", value: response?.assetCategory },
          { title: "AST_NAME", value: response?.assetName },
          { title: "AST_DEPARTMENT", value: 'COMMON_MASTERS_DEPARTMENT_' + response?.department },
          ...(response?.additionalDetails?.geometry ? [{ title: "VIEW_ON_MAP", isViewOnMap: true }] : []),

        ],
      },
      {
        title: "AST_ADDRESS_DETAILS",
        asSectionHeader: true,
        values: [
          { title: "AST_PLOT_NO", value: response?.addressDetails?.doorNo },
          { title: "AST_ADDRESS_LINE_ONE", value: response?.addressDetails?.addressLine1 },
          { title: "AST_ADDRESS_LINE_TWO", value: response?.addressDetails?.addressLine2 },
          { title: "MYCITY_CODE_LABEL", value: response?.addressDetails?.city },
          { title: "AST_PINCODE", value: response?.addressDetails?.pincode },
        ],
      },
      {
        title: "AST_DETAILS",
        asSectionHeader: true,
        values: getData(response, combinedData)

      },

      // Conditionally include AST_ALLOCATION_DETAILS
      ...(response?.assetAssignment?.isAssigned
        ? [
          {
            title: "AST_ALLOCATION_DETAILS",
            asSectionHeader: true,
            values: [
              // { title: "AST_EMP_CODE", value: response?.assetAssignment?.employeeCode },
              { title: "AST_ASSIGNED_USER", value: response?.assetAssignment?.assignedUserName },
              { title: "AST_DEPARTMENT", value: "COMMON_MASTERS_DEPARTMENT_" + response?.assetAssignment?.department },
              { title: "AST_ASSIGNED_DATE", value: formatDate(response?.assetAssignment?.assignedDate) },
              // { title: "AST_DESIGNATION", value: response?.assetAssignment?.designation },
            ],
          }
        ]
        : []),

      {
        title: "AST_DOCUMENT_DETAILS",
        additionalDetails: {
          documents: [
            {
              values: response?.documents
                ?.filter((document) => document?.fileStoreId !== null)
                ?.map((document) => ({
                  title: `ASSET_${document?.documentType}`,
                  documentType: document?.documentType,
                  documentUid: document?.documentUid,
                  fileStoreId: document?.fileStoreId,
                  status: document?.status,
                })),
            },
          ],
        },
      },
      {
        title: "AST_DEPRICIATION",
        asSectionHeader: true,
        isTable: true,
        headers: slotlistRows.length > 0
          ? [
            `${t("AST_START_DATE")}`,
            `${t("AST_END_DATE")}`,
            `${t("AST_DEPRECIATION_VALUE")}`,
            `${t("AST_BOOK_VALUE")}`,
            `${t("AST_RATE")}`,
            `${t("AST_DEPRECIATION_METHOD")}`,
            `${t("AST_OLD_BOOK_VALUE")}`
          ]
          : [`${t("AST_NO_DEPRECIATION_DATA")}`],
        tableRows: slotlistRows,
      },
      {
        title: "AST_MAINTENANCE",
        asSectionHeader: true,
        isTable: true,
        isMaintenance: true,
        headers: maintenanceListRows.length > 0
          ? [
            `${t("AST_MAINTENANCE_DATE")}`,
            `${t("AST_VENDOR")}`,
            `${t("AST_WARRANTY_STATUS")}`,
            `${t("AST_COST_OF_MAINTENANCE")}`,
            `${t("AST_MAINTENANCE_CYCLE")}`,
            `${t("AST_MAINTENANCE_DOCUMENT")}`
            // `${t("AST_MAINTENANCE_ACTION")}`
          ]
          : [`${t("AST_NO_MAINTENANCE_DATA")}`],
        tableRows: maintenanceListRows,
      },
      {
        title: "AST_DISPOSAL",  
        asSectionHeader: true,
        isTable: true,
        headers: disposalListListRows.length > 0
          ? [
            `${t("AST_DISPOSAL_DATE")}`,
            `${t("AST_REASON_DISPOSAL")}`,
            `${t("AST_GL_CODE")}`,
            `${t("AST_DISPOSAL_STATUS")}`,
            `${t("AST_AGE_OF_ASSET")}`
          ]
          : [`${t("AST_NO_DISPOSAL_DATA")}`],
        tableRows: disposalListListRows,
      },
      {
        title: "AST_ASSIGNABLE",  
        asSectionHeader: true,
        isTable: true,
        headers: assignListRows.length > 0
          ? [
            `${t("AST_ASSIGNED_USER")}`,
            `${t("AST_DEPARTMENT")}`,
            `${t("AST_DESIGNATION")}`,
            `${t("AST_EMPLOYEE_CODE")}`,
            `${t("AST_TRANSFER_DATE")}`,
            `${t("AST_RETURN_DATE")}`
          ]
          : [`${t("AST_NO_DISPOSAL_DATA")}`],
        tableRows: assignListRows,
      }
    ];
  },
  applicationDetails: async (t, tenantId, applicationNo, userType, combinedData, args) => {

    const filter = { applicationNo, ...args };
    const response = await ASSETSearch.application(tenantId, filter);

    // Fetch all data depriciation list
    const applicationDetails = await Digit.ASSETService.depriciationList({
      Asset: {
        tenantId,
        id: response?.id,
        accountId: ""
      }
    });
    const maintenanceList = await Digit.ASSETService.maintenanceList({
      AssetMaintenanceSearchCriteria: {
        tenantId,
        assetIds: [response?.id],
        "limit": 10,
        "offset": 0
      }
    });

    const disposalList = await Digit.ASSETService.disposalList({
      searchCriteria: {
        tenantId,
        assetIds: [response?.id],
        limit: 10,
        offset: 0
      }
    });

    const getAssignAsset = await Digit.ASSETService.assetAssignable({
      Asset: {
        tenantId,
        id: response?.id,
        limit: 10,
        offset: 0
      }
    });
    
    return {
      tenantId: response.tenantId,
      applicationDetails: ASSETSearch.RegistrationDetails({ Assets: response, combinedData, t, applicationDetails, maintenanceList, disposalList, getAssignAsset}),
      applicationData: response,
      transformToAppDetailsForEmployee: ASSETSearch.RegistrationDetails,

    };
  },
};
