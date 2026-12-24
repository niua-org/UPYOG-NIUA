export const citizenConfig =
    [
        {
            "head": "EWASTE_TITLE_PRODUCT_DETAILS",
            "body": [
                {
                    "route": "productdetails",
                    "component": "EWASTEProductDetails",
                    "withoutLabel": true,
                    "key": "ewdet",
                    "type": "component",
                    "nextStep": "documents",
                    "hideInEmployee": true,
                    "isMandatory": true,
                    "texts": {
                        "submitBarLabel": "EWASTE_COMMON_NEXT",
                    }
                },
            ],
        },

        {
            "head": "EWASTE_TITLE_DOCUMENT_DETAILS",
            "body": [
                {
                    "route": "documents",
                    "component": "EWASTEDocuments",
                    "withoutLabel": true,
                    "key": "documents",
                    "type": "component",
                    "nextStep": "owner-details",
                    "texts": {
                        "submitBarLabel": "EWASTE_COMMON_NEXT",
                    },

                }
            ],
        },


        {
            "head": "EWASTE_TITLE_OWNER_DETAILS",
            "body": [
                {
                    "route": "owner-details",
                    "component": "ApplicantDetails",
                    "withoutLabel": true,
                    "key": "owner",
                    "type": "component",
                    "isMandatory": true,
                    "hideInEmployee": true,
                    "nextStep": "address",
                    "texts": {
                        "header": "EWASTE_TITLE_OWNER_DETAILS",
                        "submitBarLabel": "EWASTE_COMMON_NEXT",
                    },
                    "labels": {
                        "applicantName": "EWASTE_APPLICANT_NAME",
                        "mobileNumber": "EWASTE_MOBILE_NUMBER",
                        "alternateNumber": "EWASTE_ALT_MOBILE_NUMBER",
                        "emailId": "EWASTE_EMAIL_ID",
                    },
                    "disableFields": {
                        "applicantName": true,
                        "mobileNumber": true,
                        "alternateNumber": false,
                        "emailId": false,
                    },
                    "timeLine": [
                        {
                            "currentStep": 3,
                            "actions": "EWASTE_TITLE_OWNER_DETAILS",
                        }
                    ],
                },
            ],
        },

        {
            "head": "EWASTE_LOCATION_DETAILS",
            "body": [
                {
                    "route": "address",
                    "component": "UserAddressDetails",
                    "withoutLabel": true,
                    "key": "address",
                    "type": "component",
                    "isMandatory": true,
                    "nextStep": null,
                    "texts": {
                        "header": "EWASTE_LOCATION_DETAILS",
                        "submitBarLabel": "EWASTE_COMMON_NEXT",
                    },
                    "labels": {
                        "houseNo": "EWASTE_HOUSE_NO",
                        "houseName": "EWASTE_HOUSE_NAME",
                        "streetName": "EWASTE_STREET_NAME",
                        "addressLine1": "EWASTE_ADDRESS_LINE1",
                        "addressLine2": "EWASTE_ADDRESS_LINE2",
                        "landmark": "EWASTE_LANDMARK",
                        "city": "MYCITY_CODE_LABEL",
                        "locality": "EWASTE_LOCALITY",
                        "pincode": "EW_PINCODE",
                    },
                    "requiredFields": {
                        "landmark": false,
                        "addressLine2": false,
                    },
                    "timeLine": [
                        {
                            "currentStep": 4,
                            "actions": "EWASTE_LOCATION_DETAILS",
                        }
                    ],
                },
            ],
        },
    ];