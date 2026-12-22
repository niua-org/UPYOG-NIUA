/**
 * commonConfig
 * 
 * Defines the 6-step wizard configuration for the GC (Garbage Collection) 
 * application creation flow as requested:
 * - Step 1: Property Location & PT Validation (GCPropertyLocDetails)
 * - Step 2: Owner Details (ApplicantDetails)
 * - Step 3: Property Location Details (GCAddressDetails)
 * - Step 4: Specifications, Floor Detection & Tenant Add-On (GCSpecifications)
 * - Step 5: Multi-Card Document Uploads (GCDocumentDetails)
 * - Step 6: Application Review Summary (CheckPage)
 */
export const commonConfig = [
    {
        head: "GC_TITLE_SERVICE_REGISTRATION",
        body: [
            {
                route: "info",
                component: "GCDocumentsRequired",
                withoutLabel: true,
                key: "documentsInfo",
                type: "component",
                nextStep: "garbage-propertyLocation",
                hideInEmployee: true,
                isMandatory: false
            },
            {
                route: "garbage-propertyLocation",
                component: "GCPropertyLocDetails",
                withoutLabel: true,
                key: "gcpropertylocdetails",
                type: "component",
                nextStep: "applicant-details",
                hideInEmployee: false,
                isMandatory: true,
                texts: {
                    submitBarLabel: "COMMON_SAVE_NEXT",
                    header: "GC_GARBAGE_PROPERTY_LOCATION"
                },
                timeLine: [{
                    currentStep: 1,
                    totalSteps: 6,
                    actions: "GC_GARBAGE_PROPERTY_LOCATION"
                }]
            },
            {
                route: "applicant-details",
                component: "ApplicantDetails",
                withoutLabel: true,
                key: "owner",
                type: "component",
                nextStep: "address-details",
                hideInEmployee: false,
                isMandatory: true,
                texts: {
                    submitBarLabel: "COMMON_SAVE_NEXT",
                    header: "GC_OWNER_DETAILS"
                },
                labels: {
                    applicantName: "GC_OWNER_NAME",
                    mobileNumber: "GC_MOBILE_NUMBER",
                    alternateNumber: "GC_ALT_MOBILE_NUMBER",
                    gender: "GC_GENDER",
                    dateOfBirth: "GC_DOB",
                    guardianName: "GC_GUARDIAN_NAME",
                    relationShipType: "GC_RELATIONSHIP",
                    emailId: "GC_EMAIL_ID"
                },
                disableFields: {
                    applicantName: true,
                    mobileNumber: true,
                    alternateNumber: false,
                    gender: false,
                    dateOfBirth: false,
                    guardianName: false,
                    relationShipType: false,
                    emailId: false
                },
                additionaFields: {
                    gender: true,
                    dateofBirth: true,
                    guardianName: true,
                    relationShipType: true
                },
                timeLine: [{
                    currentStep: 2,
                    totalSteps: 6,
                    actions: "GC_OWNER_DETAILS"
                }]
            },
            {
                route: "address-details",
                component: "GCAddressDetails",
                withoutLabel: true,
                key: "address",
                type: "component",
                nextStep: "garbage-specifications",
                hideInEmployee: false,
                isMandatory: true,
                texts: {
                    submitBarLabel: "COMMON_SAVE_NEXT",
                    header: "GC_ADDRESS_DETAILS"
                },
                disableFields: {
                    address: true
                },
                timeLine: [{
                    currentStep: 3,
                    totalSteps: 6,
                    actions: "GC_ADDRESS_DETAILS"
                }]
            },
            {
                route: "garbage-specifications",
                component: "GCSpecifications",
                withoutLabel: true,
                key: "gcspecifications",
                type: "component",
                nextStep: "garbage-documents",
                hideInEmployee: false,
                isMandatory: true,
                texts: {
                    submitBarLabel: "COMMON_SAVE_NEXT",
                    header: "GC_GARBAGE_SPECIFICATIONS"
                },
                timeLine: [{
                    currentStep: 4,
                    totalSteps: 6,
                    actions: "GC_GARBAGE_SPECIFICATIONS"
                }]
            },
            {
                route: "garbage-documents",
                component: "GCDocumentDetails",
                withoutLabel: true,
                key: "gcdocuments",
                type: "component",
                nextStep: null,
                hideInEmployee: false,
                isMandatory: true,
                texts: {
                    submitBarLabel: "COMMON_SAVE_NEXT",
                    header: "GC_GARBAGE_DOCUMENTS"
                },
                timeLine: [{
                    currentStep: 5,
                    totalSteps: 6,
                    actions: "GC_GARBAGE_DOCUMENTS"
                }]
            },
            {
                route: "check",
                component: "CheckPage",
                withoutLabel: true,
                key: "check",
                type: "component",
                nextStep: null,
                hideInEmployee: false,
                isMandatory: true,
                texts: {
                    submitBarLabel: "COMMON_SAVE_NEXT",
                    header: "GC_APPLICATION_SUMMARY"
                },
                timeLine: [{
                    currentStep: 6,
                    totalSteps: 6,
                    actions: "GC_APPLICATION_SUMMARY"
                }]
            }
        ]
    }
];