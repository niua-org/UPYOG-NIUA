/**
 * @file createfamilyconfig.js
 * @description Configuration for the Create Family Flow
 * 
 * 
 * @usage
 * Used to define steps and navigation in the PPP.
 */


export const createfamilyconfig =
    [
        {
            "head": "FAMILY_INFO_PAGE_HEADER",
            "body": [
                {
                    "route": "info",
                    "component": "FamilyInfoPage",
                    "withoutLabel": true,
                    "key": "info",
                    "type": "component",
                    "nextStep": "profileDetails",
                    "texts": {
                        "submitBarLabel": "COMMON_NEXT",
                        "header": "FAMILY_INFO_PAGE_HEADER",
                        "cardText": "",
                    },
                    "timeLine":[{
                        "currentStep":1,
                        "actions":"ES_TITLE_INFO"
                    }]
                },
            ],
        },
        {
            "head": "ES_TITLE_PROFILE_DETAILS",
            "body": [
                {
                    "route": "profileDetails",
                    "component": "CreateProfile",
                    "withoutLabel": true,
                    "key": "profileDetails",
                    "type": "component",
                    "nextStep": "familyDetails",
                    "hideInEmployee": true,
                    "isMandatory": true,
                    "texts": {
                        "submitBarLabel": "COMMON_SAVE_NEXT",
                        "header": "ES_TITLE_PROFILE_DETAILS",
                        "cardText": "",
                    },
                    "timeLine":[{
                        "currentStep":2,
                        "actions":"ES_TITLE_PROFILE_DETAILS"
                    }]
                },
            ],
        },
        {
            "head": "ES_TITLE_FAMILY_DETAILS",
            "body": [
                {
                    "route": "familyDetails",
                    "component": "FamilyDetails",
                    "withoutLabel": true,
                    "key": "allFamilyDetails",
                    "type": "component",
                    "nextStep": "propertyDetails",
                    "hideInEmployee": true,
                    "isMandatory": true,
                    "texts": {
                        "submitBarLabel": "COMMON_SAVE_NEXT",
                        "header": "ES_TITLE_FAMILY_DETAILS",
                        "cardText": "",
                    },
                    "timeLine":[{
                        "currentStep":3,
                        "actions":"ES_TITLE_FAMILY_DETAILS"
                    }]
                },
            ],
        },
        {
            "head": "ES_TITILE_PROPERTY_DETAILS",
            "body": [
                {
                    "route": "propertyDetails",
                    "component": "PropertyDetails",
                    "withoutLabel": true,
                    "key": "property",
                    "type": "component",
                    "isMandatory": true,
                    "hideInEmployee": true,
                    "autoFetchProperties": true,
                    "nextStep": "incomeDetails",
                    "texts": {
                        "submitBarLabel": "COMMON_SAVE_NEXT",
                        "header": "ES_TITILE_PROPERTY_DETAILS",
                        "cardText": "",
                    },
                    "timeLine":[{
                        "currentStep":4,
                        "actions":"ES_TITILE_PROPERTY_DETAILS"
                    }]
                },
            ],
        },
        {
            "head": "ES_TITLE_INCOME_DETAILS",
            "body": [
                {
                    "route": "incomeDetails",
                    "component": "IncomeDetails",
                    "withoutLabel": true,
                    "key": "income",
                    "type": "component",
                    "isMandatory": true,
                    "hideInEmployee": true,
                    "nextStep": "vehicles",
                    "texts": {
                        "submitBarLabel": "COMMON_SAVE_NEXT",
                        "header": "ES_TITLE_INCOME_DETAILS",
                        "cardText": "",
                    },
                    "timeLine":[{
                        "currentStep":5,
                        "actions":"ES_TITLE_INCOME_DETAILS"
                    }]
                },
            ],
        },
        {
            "head": "ES_TITLE_VEHICLE_DETAILS",
            "body":
                [
                    {
                        "route": "vehicles",
                        "component": "VehicleDetails",
                        "withoutLabel": true,
                        "texts": {
                            "submitBarLabel": "COMMON_SAVE_NEXT",
                            "header": "ES_TITLE_VEHICLE_DETAILS",
                        },
                        "key": "vehicles",
                        "nextStep": "otherDetails",
                        "isMandatory": true,
                        "type": "component",
                        "timeLine":[{
                            "currentStep":6,
                            "actions":"ES_TITLE_VEHICLE_DETAILS"
                        }]
                    },
                ],
        },
        {
            "head": "ES_TITLE_OTHER_DETAILS",
            "body": [
                {
                    "route": "otherDetails",
                    "component": "OtherDetails",
                    "withoutLabel": true,
                    "key": "otherDetails",
                    "nextStep": "checkPage",
                    "isMandatory": true,
                    "type": "component",
                    "hideInEmployee": true,
                    "texts": {
                        "submitBarLabel": "COMMON_SAVE_NEXT",
                        "header": "ES_TITLE_OTHER_DETAILS",
                    },
                    "timeLine":[{
                        "currentStep":7,
                        "actions":"ES_TITLE_OTHER_DETAILS"
                    }]
                },
            ],
        },
        {
            "head": "ES_TITLE_CHECK_YOUR_DETAILS",
            "body": [{
                "route": "checkPage",
                "component": "FamilyCheckPage",
                "key": "checkPage",
                "nextStep": "familyMembers",
                "isMandatory": true,
                "type": "component",
                "timeLine": [{ 
                    "currentStep": 8, 
                    "actions": "ES_TITLE_CHECK_YOUR_DETAILS" 
                }],
                "texts": { 
                    "submitBarLabel": "COMMON_NEXT", 
                    "header": "ES_TITLE_CHECK_YOUR_DETAILS" 
                }
            }]
        },
        {
            "head": "FAMILY_MEMBER_ADDED_TITLE",
            "body": [{
                "route": "familyMembers",
                "component": "FamilyMemberAdded",
                "key": "familyMembers",
                "nextStep": "previewDetails",
                "isMandatory": true,
                "type": "component",
                "timeLine": [{
                    "currentStep": 9,
                    "actions": "FAMILY_MEMBER_ADDED_TITLE"
                }],
                "texts": {
                    "submitBarLabel": "COMMON_NEXT",
                    "header": "FAMILY_MEMBER_ADDED_TITLE"
                }
            }]
        },
        {
            "head": "PREVIEW_DETAILS",
            "body": [{
                "route": "previewDetails",
                "component": "FamilyPreviewDetails",
                "key": "previewDetails",
                "nextStep": "selfAttested",
                "isMandatory": true,
                "type": "component",
                "timeLine": [{
                    "currentStep": 10,
                    "actions": "PREVIEW_DETAILS"
                }],
                "texts": {
                    "submitBarLabel": "COMMON_NEXT",
                    "header": "PREVIEW_DETAILS"
                }
            }]
        },
        {
            "head": "SELF_ATTESTED",
            "body": [{
                "route": "selfAttested",
                "component": "FamilySelfAttested",
                "key": "selfAttested",
                "nextStep": "submitFamily",
                "isMandatory": true,
                "type": "component",
                "timeLine": [{
                    "currentStep": 11,
                    "actions": "SELF_ATTESTED"
                }],
                "texts": {
                    "submitBarLabel": "COMMON_NEXT",
                    "header": "SELF_ATTESTED"
                }
            }]
        },
        {
            "head": "SUBMIT_FAMILY",
            "body": [{
                "route": "submitFamily",
                "component": "SubmitFamily",
                "key": "submitFamily",
                "nextStep": null,
                "isMandatory": true,
                "type": "component",
                "timeLine": [{
                    "currentStep": 12,
                    "actions": "SUBMIT_FAMILY"
                }],
                "texts": {
                    "submitBarLabel": "CREATE_FAMILY_ID_BTN",
                    "header": "SUBMIT_FAMILY"
                }
            }]
        }

    ];