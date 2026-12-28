/** Shared section registry and route metadata for the street vending application flows. */
export const Config =
[
    {
        "head": "ES_TITILE_OWNER_DETAILS",
        "body": [
            {
                "route":"info",
                "component":"SVRequiredDoc",
                "nextStep": "applicant-details",
                "key": "Documents"
            },
            {
                "route": "applicant-details",
                "component": "SVApplicantDetails",
                "withoutLabel": true,
                "key": "owner",
                "type": "component",
                "nextStep": "business-details",
                "hideInEmployee": true,
                "isMandatory": true,
                "texts": {
                    "submitBarLabel": "COMMON_SAVE_NEXT",
                    "header": "SV_VENDOR_PERSONAL_DETAILS",
                }
            },
            {
                "route": "business-details",
                "component": "SVBusinessDetails",
                "withoutLabel": true,
                "key": "businessDetails",
                "type": "component",
                "nextStep": "address-details",
                "hideInEmployee": true,
                "isMandatory": true,
                "texts": {
                    "submitBarLabel": "COMMON_SAVE_NEXT",
                    "header": "SV_VENDOR_BUSINESS_DETAILS",
                }
            },
            {
                "route": "address-details",
                "component": "SVAdrressDetails",
                "withoutLabel": true,
                "key": "address",
                "type": "component",
                "nextStep": "correspondence-address-details",
                "hideInEmployee": true,
                "isMandatory": true,
                "texts": {
                    "submitBarLabel": "COMMON_SAVE_NEXT",
                    "header": "SV_ADDRESS_DETAILS",
                }
            },
            {
                "route": "correspondence-address-details",
                "component": "SVAdrressDetails",
                "withoutLabel": true,
                "key": "correspondenceAddress",
                "type": "component",
                "nextStep": "bank-details",
                "hideInEmployee": true,
                "isMandatory": true,
                "texts": {
                    "submitBarLabel": "COMMON_SAVE_NEXT",
                    "header": "SV_CORRESPONDENCE_ADDRESS_DETAILS",
                }
            },
            {
                "route": "bank-details",
                "component": "SVBankDetails",
                "withoutLabel": true,
                "key": "bankdetails",
                "type": "component",
                "nextStep": "document-details",
                "hideInEmployee": true,
                "isMandatory": true,
                "texts": {
                    "submitBarLabel": "COMMON_SAVE_NEXT",
                    "header": "SV_BANK_DETAILS",
                }
            },
            {
                "route": "document-details",
                "component": "SVDocumentsDetail",
                "type": "component",
                "nextStep": "special-category",
                "isMandatory": true,
                "key": "documents",
                "texts": {
                    "header": "SV_DOCUMENT_DETAILS_LABEL",
                    "reviewHeader": "SV_BOOKING_UPLOAD_DOCUMENTS",
                    "submitBarLabel": "COMMON_SAVE_NEXT"
                }
            },
            {
                "route": "special-category",
                "component": "SVSpecialCategory",
                "withoutLabel": true,
                "key": "specialCategoryData",
                "type": "component",
                "nextStep": null,
                "hideInEmployee": true,
                "isMandatory": true,
                "texts": {
                    "submitBarLabel": "COMMON_SAVE_NEXT",
                    "header": "SV_SPECIAL_CATEGORY_DETAILS",
                }
            },
            
        ],
    },
];
const citizenSections = Config.flatMap(({ body }) => body.filter(({ hideInCitizen }) => !hideInCitizen));

/** New Citizen application screens and their registered form components. */
export const citizenConfig = [
  {
    route: "info",
    head: "SV_REQ_SCREEN_LABEL",
    nextStep: "booking-details",
    body: citizenSections.filter(({ route }) => route === "info"),
  },
  {
    route: "booking-details",
    head: "SV_VENDOR_DETAILS",
    nextStep: "check",
    body: citizenSections.filter(({ route }) => route !== "info"),
  },
  {
    route: "check",
    head: "SV_SUMMARY_PAGE",
    nextStep: null,
    body: [],
  },
];
