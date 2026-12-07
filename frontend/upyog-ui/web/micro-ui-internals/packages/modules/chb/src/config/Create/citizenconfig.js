// Route order drives the citizen progress indicator.
export const bookingSteps = [
  { route: "searchvenue", title: "Search Venue" },
  { route: "info", title: "Required Documents" },
  { route: "booking-details", title: "Booking Details" },
  { route: "check", title: "Summary" },
];

// These sections share one Booking Details route and retain their existing payload keys.
export const bookingSections = [
  { route: "applicant-details", component: "CHBCitizenDetails", key: "ownerss", title: "Applicant Details", description: "Enter the applicant’s name and contact information." },
  { route: "event-details", component: "CHBSlotDetails", key: "slots", title: "Event Details", description: "Tell us about the purpose of your booking." },
  { route: "address-details", component: "CHBAddressDetails", key: "address", title: "Address Details", description: "Provide the applicant’s address for this application." },
  { route: "bank-details", component: "CHBBankDetails", key: "bankdetails", title: "Bank Details", description: "Enter the bank account information." },
  { route: "documents", component: "CHBDocumentDetails", key: "documents", title: "Upload Documents", description: "Upload the required proofs." },
];
