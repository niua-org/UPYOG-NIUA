// Route order drives the citizen progress indicator.
export const bookingSteps = [
  { route: "searchads", title: "ADS_SEARCH" },
  { route: "info", title: "ADS_REQ_SCREEN_LABEL" },
  { route: "booking-details", title: "ADS_BOOKING_DETAILS" },
  { route: "check", title: "ADS_SUMMARY" },
];

// These sections share one Booking Details route and retain their existing payload keys.
export const bookingSections = [
  {
    route: "applicant-details",
    component: "ADSCitizenDetails",
    key: "applicant",
    title: "ADS_APPLICANT_DETAILS",
    description: "ADS_BOOKING_APPLICANT_HELP",
  },
  {
    route: "address-details",
    component: "UserAddressDetails",
    key: "address",
    title: "ADS_ADDRESS_DETAILS",
    description: "ADS_BOOKING_ADDRESS_HELP",
  },
  {
    route: "document-details",
    component: "ADSDocumentDetails",
    key: "documents",
    title: "ADS_DOCUMENTS_DETAILS",
    description: "ADS_BOOKING_DOCUMENTS_HELP",
  },
];
