import { checkForNA } from "./index";

// Utility function to capitalize the first letter of a string
const capitalize = (text) => text.substr(0, 1).toUpperCase() + text.substr(1);

// Utility function to convert a ULB (Urban Local Body) name to camel case
const ulbCamel = (ulb) => ulb.toLowerCase().split(" ").map(capitalize).join(" ");

// Function to generate acknowledgment data for an E-Waste application
const getEwAcknowledgementData = async (application, tenantInfo, t, response) => {
  // Fetching file details for the documents associated with the application
  const filesArray = application?.documents?.map((value) => value?.fileStoreId);
  const res = filesArray?.length > 0 && (await Digit.UploadServices.Filefetch(filesArray, Digit.ULBService.getStateId()));

  // Returning the acknowledgment data object
  return {
    t: t, // Translation function
    tenantId: tenantInfo?.code, // Tenant ID
    name: `${t(tenantInfo?.i18nKey)} ${ulbCamel(t(`ULBGRADE_${tenantInfo?.city?.ulbGrade.toUpperCase().replace(" ", "_").replace(".", "_")}`))}`, // Tenant name with ULB grade
    email: tenantInfo?.emailId, // Tenant email ID
    applicationNumber: application?.requestId, // Application request ID
    phoneNumber: tenantInfo?.contactNumber, // Tenant contact number
    heading: t("ACKNOWLEDGEMENT"), // Heading for the acknowledgment
    details: [
      {
        title: t("EW_APPLICANT_DETAILS"), // Section title for applicant details
        values: [
          { title: t("EW_APPLICANT_NAME"), value: t(checkForNA(application?.applicant?.applicantName)) }, // Applicant name
          { title: t("EW_MOBILE_NUMBER"), value: t(checkForNA(application?.applicant?.mobileNumber)) }, // Applicant mobile number
          { title: t("EWASTE_ALT_MOBILE_NUMBER"), value: t(checkForNA(application?.applicant?.altMobileNumber)) }, // Alternate mobile number
          { title: t("EWASTE_EMAIL_ID"), value: t(checkForNA(application?.applicant?.emailId)) }, // Applicant email ID
        ],
      },
      {
        title: t("EW_ADDRESS_DETAILS"), // Section title for address details
        values: [
          { title: t("EWASTE_HOUSE_NO"), value: t(checkForNA(application?.address?.doorNo)) }, // House number
          { title: t("EWASTE_HOUSE_NAME"), value: t(checkForNA(application?.address?.buildingName)) }, // House name
          { title: t("EWASTE_STREET_NAME"), value: t(checkForNA(application?.address?.street)) }, // Street name
          { title: t("EWASTE_ADDRESS_LINE1"), value: t(checkForNA(application?.address?.addressLine1)) }, // Address line 1
          { title: t("EWASTE_ADDRESS_LINE2"), value: t(checkForNA(application?.address?.addressLine2)) }, // Address line 2
          { title: t("EW_CITY"), value: t(checkForNA(application?.address?.city)) }, // City
          { title: t("EWASTE_LOCALITY"), value: t(checkForNA(application?.address?.locality?.code)) }, // Locality
          { title: t("COMMON_WARD"), value: t(checkForNA(application?.address?.ward)) }, // Ward
          { title: t("EW_PINCODE"), value: t(checkForNA(application?.address?.pincode)) }, // Pincode
          { title: t("EWASTE_LANDMARK"), value: t(checkForNA(application?.address?.landmark)) }, // Landmark
        ],
      },
      {
        tableData: {
          title: t("EW_PRODUCT_DETAILS"), // Section title for product details
          rows: application.ewasteDetails, // Product details rows
        },
      },
      {
        title: t("ES_EW_ACTION_FINALAMOUNT"), // Section title for final amount
        values: [
          { title: t("EWASTE_NET_PRICE"), value: "₹ " + application?.calculatedAmount }, // Net price
        ],
      },
    ],
  };
};

export default getEwAcknowledgementData; // Exporting the function