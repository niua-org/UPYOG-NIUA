/** Wizard screens and their child components. Booking Details renders its body as accordions. */
export const citizenConfig = [
  {
    route: "searchvenue",
    head: "CHB_VENUE_SEARCH",
    body: [
      {
        route: "searchvenue",
        component: "VenueSearch",
        key: "slotlist",
        type: "component",
        nextStep: "info"
      }
    ]
  },
  {
    route: "info",
    head: "CHB_REQ_SCREEN_LABEL",
    body: [
      {
        route: "info",
        component: "CHBRequiredDoc",
        key: "Documents",
        type: "component",
        nextStep: "booking-details"
      }
    ]
  },
  {
    route: "booking-details",
    nextStep: "check",
    head: "CHB_BOOKING_DETAILS",
    body: [
      {
        route: "applicant-details",
        component: "CHBCitizenDetails",
        key: "ownerss",
        type: "component",
        withoutLabel: true,
        nextStep: "event-details",
        hideInEmployee: true,
        isMandatory: true,
        texts: {
          header: "CHB_APPLICANT_DETAILS",
          submitBarLabel: "CHB_COMMON_NEXT",
          description: "CHB_BOOKING_APPLICANT_HELP"
        }
      },
      {
        route: "event-details",
        component: "CHBSlotDetails",
        key: "slots",
        type: "component",
        withoutLabel: true,
        nextStep: "address-details",
        hideInEmployee: true,
        isMandatory: true,
        texts: {
          header: "CHB_EVENT_DETAILS",
          submitBarLabel: "CHB_COMMON_NEXT",
          description: "CHB_BOOKING_EVENT_HELP"
        }
      },
      {
        route: "address-details",
        component: "CHBAddressDetails",
        key: "address",
        type: "component",
        withoutLabel: true,
        nextStep: "bank-details",
        hideInEmployee: true,
        isMandatory: true,
        texts: {
          header: "CHB_ADDRESS_DETAILS",
          submitBarLabel: "CHB_COMMON_NEXT",
          description: "CHB_BOOKING_ADDRESS_HELP"
        }
      },
      {
        route: "bank-details",
        component: "CHBBankDetails",
        key: "bankdetails",
        type: "component",
        withoutLabel: true,
        nextStep: "documents",
        texts: {
          header: "CHB_BANK_DETAILS",
          submitBarLabel: "CHB_COMMON_NEXT",
          description: "CHB_BOOKING_BANK_HELP"
        }
      },
      {
        route: "documents",
        component: "CHBDocumentDetails",
        key: "documents",
        type: "component",
        withoutLabel: true,
        nextStep: null,
        texts: {
          header: "CHB_UPLOAD_DOCUMENTS",
          submitBarLabel: "CHB_COMMON_NEXT",
          description: "CHB_BOOKING_DOCUMENTS_HELP"
        }
      }
    ]
  },
  {
    route: "check",
    head: "CHB_SUMMARY",
    body: [
      {
        route: "check",
        component: "CHBCheckPage",
        type: "component",
        nextStep: "acknowledgement"
      }
    ]
  }
];

/** Ordered screen labels and destinations used by the progress indicator and navigation. */
export const bookingSteps = citizenConfig.map(({ route, head, nextStep, body }) => ({
  route,
  title: head,
  nextStep: nextStep === undefined ? body.find((entry) => entry.route === route)?.nextStep : nextStep
}));

/** Booking Details field groups shared by the form and Summary. */
export const bookingSections = citizenConfig.find(({ route }) => route === "booking-details").body.map(
  ({ route, component, key, texts }) => ({ route, component, key, title: texts.header, description: texts.description })
);
