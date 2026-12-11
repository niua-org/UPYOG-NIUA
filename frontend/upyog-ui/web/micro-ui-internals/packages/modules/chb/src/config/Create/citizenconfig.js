// Route order drives the citizen progress indicator.
export const bookingSteps = [
  { route: "searchvenue", title: "CHB_VENUE_SEARCH" },
  { route: "info", title: "CHB_REQ_SCREEN_LABEL" },
  { route: "booking-details", title: "CHB_BOOKING_DETAILS" },
  { route: "check", title: "CHB_SUMMARY" },
];

// These sections share one Booking Details route and retain their existing payload keys.
// New CHB_BOOKING_*_HELP keys describe the accordion sections. English defaults cover deployments awaiting localization updates.
export const bookingSections = [
  { route: "applicant-details", component: "CHBCitizenDetails", key: "ownerss", title: "CHB_APPLICANT_DETAILS", description: "CHB_BOOKING_APPLICANT_HELP", descriptionDefault: "Enter the applicant’s name and contact information." },
  { route: "event-details", component: "CHBSlotDetails", key: "slots", title: "CHB_EVENT_DETAILS", description: "CHB_BOOKING_EVENT_HELP", descriptionDefault: "Tell us about the purpose of your booking." },
  { route: "address-details", component: "CHBAddressDetails", key: "address", title: "CHB_ADDRESS_DETAILS", description: "CHB_BOOKING_ADDRESS_HELP", descriptionDefault: "Provide the applicant’s address for this application." },
  { route: "bank-details", component: "CHBBankDetails", key: "bankdetails", title: "CHB_BANK_DETAILS", description: "CHB_BOOKING_BANK_HELP", descriptionDefault: "Enter the bank account information." },
  { route: "documents", component: "CHBDocumentDetails", key: "documents", title: "CHB_UPLOAD_DOCUMENTS", description: "CHB_BOOKING_DOCUMENTS_HELP", descriptionDefault: "Upload the required proofs." },
];
