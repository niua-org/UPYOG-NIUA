import React, {useEffect, useState} from "react";
import { SubmitBar, Card, CardLabel, CardSectionHeader, CardText, Dropdown, Header, Toast, InfoIcon, SectionAccordion, SearchIconSvg } from "@nudmcdgnpm/digit-ui-react-components";
import BookingPopup from "../components/BookingPopup";
import VenueDetails from "../components/VenueDetails";
import DateRangeFilter from "../components/DateRangeFilter";
import {format} from "date-fns";
import ApplicationTable from "../components/inbox/ApplicationTable";
import { useLocation } from "react-router-dom";


/**
 * VenueSearch Component
 *
 * This component is responsible for searching venue availability, displaying
 * available booking slots, allowing users to select one or more consecutive
 * slots, and initiating the Community Hall Booking flow.
 *
 * ---------------------------------------------------------------------------
 * Component Update Date: 16-Jul-2026
 * ---------------------------------------------------------------------------
 *
 * Issue:
 * Previously, when a user searched for a date range (e.g. 17-Jul to 19-Jul)
 * but selected only a subset of dates (e.g. only 17-Jul), the original search
 * date range was being carried throughout the booking flow. As a result:
 *
 * - TimerValues was validating the entire searched date range instead of the
 *   selected booking dates.
 * - CHBCitizenDetails received the original search dates.
 * - The final booking payload sent bookingStartDate and bookingEndDate based
 *   on the search filters instead of the user's actual selected dates.
 *
 * Root Cause:
 * Updating the shared `searchData` state during booking triggered the
 * `useEffect([searchData])`, which re-fetched slot availability and cleared
 * `bookingSlotDetails`, resulting in incorrect booking data.
 *
 * Fix Implemented:
 * - Preserved the original `searchData` as the search filter state.
 * - Created an `updatedSearchData` object at booking time using only the
 *   selected booking dates.
 * - Passed the updated search data through the booking flow via the modal
 *   instead of mutating the original search state.
 * - Updated `goNext()` to accept a searchData parameter so subsequent screens
 *   (Citizen Details, TimerValues, Booking Payload, etc.) receive the selected
 *   booking dates rather than the searched date range.
 */

const VenueSearch = ({ t, config, onSelect, userType, formData }) => {
  const { state } = useLocation();
  const { selectedVenueType, selectedCommunityHall } = state || {};
  // The wizard supplies saved search values only for the document-screen Back exception.
  const previous = formData?.slotlist;
  // Empty-result actions return users to the existing date and slot controls.
  const dateControl = React.useRef(null);
  const slotControl = React.useRef(null);
    const isMobile = window.Digit.Utils.browser.isMobile();
    const tenantId = Digit.ULBService.getCitizenCurrentTenant(true) || Digit.ULBService.getCurrentTenantId();
  const [venueTypes, setVenueTypes] = useState(selectedVenueType || previous?.venueTypes || "");
  const [venueName, setVenueNames] = useState(selectedCommunityHall || previous?.venueName || "");
  const [venueCode, setVenueCode] = useState(previous?.venueCode || "");
  const [bookingDate, setBookingDate] = useState(previous?.bookingDate || null);
  const [searchData, setSearchData] = useState(previous?.searchData || {});
  const [bookingSlotDetails, setBookingSlotDetails] = useState(previous?.bookingSlotDetails || []);
    const [existingDataSet, setExistingDataSet] = useState("");
  const [slots, setSlots] = useState(previous?.slots || "");
    const [showModal,setShowModal] = useState(null);
    const [showToast, setShowToast] = useState(null);
    const [showTable, setShowTable] = useState(false);
  const [showDetails, setShowDetails] = useState(false);
    const [data, setData] = useState([]);

    const { data: venueLists } = Digit.Hooks.useEnabledMDMS(tenantId, "CHB", [{ name: "Venues" }],
    {
      select: (data) => {
        const formattedData = data?.["CHB"]?.["Venues"]
        return formattedData;
      },
    });

    const { data: venueNames } = Digit.Hooks.useEnabledMDMS(tenantId, "CHB", [{ name: `${venueTypes?.parentMasterType}` }],
    {
      select: (data) => {
        const formattedData = data?.["CHB"]?.[`${venueTypes?.parentMasterType}`]
        return formattedData;
      },
    });

    const { data: venueCodes } = Digit.Hooks.useEnabledMDMS(tenantId, "CHB", [{name: venueName?.childMasterCode, filter: "[?(@.venueCode=='" + venueName?.code + "')]"}],
    {
      select: (data) => data?.CHB?.[venueName?.childMasterCode],
    }
  );



    let venues = [];
    venueLists && venueLists.map((venue) => {
        venues.push({i18nKey: `${venue.code}`, code: `${venue.code}`, value: `${venue.name}`, timeSlots: venue.timeSlot, parentMasterType:venue.parentMasterType});
    });

    let venuenames = [];
    venueNames && venueNames.map((venuename) => {
        venuenames.push({
          i18nKey: `${venuename.code}`, 
          code: `${venuename.code}`, 
          value: `${venuename.venueName}`, 
          childMasterCode: `${venuename.childMasterCode}`,
          address: `${venuename.address}`,
          contactDetails: `${venuename.contactDetails}`,
          geoLocation: `${venuename.geoLocation}`,
          parkDescription: `${venuename.parkDescription}`,
          termsAndCondition: `${venuename.termsAndCondition}`,
          venueDescription: `${venuename.venueDescription}`,
          venueId: `${venuename.venueId}`
        });
    });

    let venuecode = [];
    venueCodes && venueCodes.map((venuecodes) => {
        venuecode.push({i18nKey: `${venuecodes.code}`, code: `${venuecodes.code}`, value: `${venuecodes.venueCode}`, timeSlot: venuecodes?.timeSlot });
    });

    const timeSlotOptions = venueCode?.timeSlot?.map(slot => ({
      ...slot,
      i18nKey: `${slot.from} - ${slot.to}`,
      code: slot.id,
    })) || [];



    const columns = [
    { Header: t("CHB_VENUE_NAME_LABEL"), accessor: "name" },
    { Header: `${t("CHB_ADDRESS")}`, accessor: "address" },
    { Header: t("CHB_HALL_CODE_LABEL"), accessor: "venueCode" },
    { Header: `${t("CHB_BOOKING_DATE")}`, accessor: "bookingDate" },
    { Header: `${t("CHB_STATUS")}`, accessor: "status" },
  ];


  // useEffect to close the toast automatically after 2 sec
    useEffect(() => {
    if (showToast) {
      const timer = setTimeout(() => {
        setShowToast(null);
      }, 2000);

      return () => clearTimeout(timer);
    }
  }, [showToast]);

  const handleViewReportClick = () => {
    if (venueName) {
      // Trigger the popup
      setShowDetails(true); 
    } else {
      // Show toast message
      setShowToast({ error: true, label: t("SELECT_VENUE") });
    }
  };

  const handleRowSelection = (rowIndex) => {
    setBookingSlotDetails((prevSelectedRows) => {
      const updatedSelectedRows = prevSelectedRows.some(row => row.slotId === data[rowIndex].slotId) ?
        prevSelectedRows.filter(row => row.slotId !== data[rowIndex].slotId) :
        [...prevSelectedRows, data[rowIndex]];
      return updatedSelectedRows.sort((a, b) => a.slotId - b.slotId);
    });
  };

  const goNext = (searchDataToUse = searchData) => {
    onSelect(config.key, {
      bookingSlotDetails, venueTypes, venueName, venueCode, bookingDate, slots,
      searchData: searchDataToUse, existingDataSet,
    }, false);
  };

    useEffect(() => {
      if (userType === "citizen") {
        goNext();
      }
    }, [bookingSlotDetails, venueTypes, venueName, venueCode, bookingDate, searchData]);

  const handleBookClick = () => {
    const sortedSlots = [...bookingSlotDetails].sort((a, b) => a.slotId - b.slotId);
    if (!sortedSlots.length) {
      setShowToast({ error: true, label: t("CHB_SELECT_AT_LEAST_ONE_SLOT") });
      return;
    }
    if (sortedSlots.some((slot, index) => index > 0 && slot.slotId !== sortedSlots[index - 1].slotId + 1)) {
      setShowToast({ error: true, label: t("CHB_SELECT_CONSECUTIVE_SLOT") });
      return;
    }

    // Reserve the selected dates within the search window.
    const dates = sortedSlots.map(({ bookingDate }) => bookingDate.split("-").reverse().join("-")).sort();
    setShowModal({ ...searchData, bookingStartDate: dates[0], bookingEndDate: dates[dates.length - 1] });
  };

  const handleSearch = () => {
    const selectedVenueName = venueName?.code || "";
    const startDate = bookingDate?.startDate ? format(new Date(bookingDate.startDate), "yyyy-MM-dd"): "";
    const endDate = bookingDate?.totalDays === 1 ? startDate : bookingDate?.endDate ? format(new Date(bookingDate.endDate), "yyyy-MM-dd") : "";
    const selectedVenueCode = venueCode?.code || "";

    if (selectedVenueName && startDate && endDate && selectedVenueCode) {
      const filters = {
        venueCode: selectedVenueName,
        bookingStartDate: startDate,
        bookingEndDate: endDate,
        hallAddress: venueName?.address,
        unitCode: selectedVenueCode,
        fromTime: slots?.from,
        toTime: slots?.to
      };

      setSearchData(filters);
    } else {
      setShowToast({ error: true, label: t("VENUE_SELECT_DATE_HALLCODE")});
    }
  };

  const {data: slotSearchData, refetch} = Digit.Hooks.chb.useChbSlotSearch({tenantId,
    filters: {
      venueCode: searchData?.venueCode,
      unitCode: searchData?.unitCode,
      bookingStartDate: searchData?.bookingStartDate,
      bookingEndDate: searchData?.bookingEndDate,
      fromTime: searchData?.fromTime,
      toTime: searchData?.toTime,
      isTimerRequired: false,
    },
  });

    useEffect(() => {
      console.log(slotSearchData, 'slotSearchData', slotSearchData?.hallSlotAvailabiltityDetails)
      if (searchData?.venueCode && slotSearchData?.hallSlotAvailabiltityDetails) {
          const newData =
            slotSearchData.hallSlotAvailabiltityDetails.map(
              (slot, index) => ({
                slotId: index + 1,
                name: venueName?.value,
                address: venueName?.address,
                venueCode: slot.code,
                bookingDate: slot.bookingDate,
                isAvailable: slot.slotStaus === "AVAILABLE",
                status:
                  slot.slotStaus === "AVAILABLE" ? (
                    <div className="sla-cell-success">
                      {t("CHB_SLOT_AVAILABLE")}
                    </div>
                  ) : (
                    <div className="sla-cell-error">
                      {t("CHB_SLOT_BOOKED")}
                    </div>
                  ),
              })
            );

          setData(newData);
          setShowTable(true);
        }
    }, [slotSearchData, searchData?.venueCode, t]);

    useEffect(() => {
      if (searchData?.venueCode) {
        refetch();
        setBookingSlotDetails([]);
      }
    }, [searchData]);

  const checkboxColumn = {
    id: "selection",
    Header: () => (
      <div className="chb-chbsearch-hall-spacing">
        <input
          type="checkbox"
          checked={bookingSlotDetails.length === data.length}
          disabled={data.every(row => !row.isAvailable)}
          onChange={() => {
            if (bookingSlotDetails.length === data.length) {
              setBookingSlotDetails([]);
            } else {
              const allRows = data.filter(row => row.isAvailable);
              setBookingSlotDetails(allRows);
            }
          }}
        />
      </div>
    ),
    Cell: ({ row }) => (
      <div className="chb-chbsearch-hall-spacing">
        <input
          type="checkbox"
          checked={bookingSlotDetails.some(selectedRow => selectedRow.slotId === row.original.slotId)}
          onChange={() => handleRowSelection(row.index)}
          disabled={!row.original.isAvailable} // Disable checkbox if status is "Booked"
        />
      </div>
    ),
  };

  const enhancedColumns = [checkboxColumn, ...columns];

    return(
    <React.Fragment>
        <div role="heading" aria-level={1}><Header>{t("CHB_SEARCH_VENUE_TITLE")}</Header></div>
        <CardText className="chb-flow-intro">{t("CHB_SEARCH_VENUE_INTRO")}</CardText>
        {/* Venue & Availability shares the panel styling and stays open. */}
        <SectionAccordion
          collapsible={false}
          className="chb-flow-card"
          headerClassName="chb-flow-card-heading chb-flow-actions chb-venue-availability-heading"
          aria-labelledby="chb-venue-availability"
          summary={<>
            <div className="chb-venue-section-heading" role="heading" aria-level={2}><CardSectionHeader id="chb-venue-availability">{t("CHB_VENUE_AVAILABILITY")}</CardSectionHeader></div>
            <small>{t("CHB_FIELDS_MANDATORY")}</small>
          </>}
        >
          <div className="chb-flow-panel">
            {/* Group venue type, name, and code on one row. */}
            <div className="chb-search-fields chb-search-three">
              <div><CardLabel>{t("CHB_VENUE_TYPE_LABEL")}<span className="astericColor"> *</span></CardLabel>
                <Dropdown
                    t={t}
                    option={venues}
                    className="form-field chb-wizard-dropdown"
                    selected={venueTypes}
                    select={(selected) => {
                        setVenueTypes(selected);
                        setVenueNames("");
                        setSlots("");
                        setVenueCode("");
                    }}
                    placeholder={t("CHB_VENUE_TYPE_PLACEHOLDER")}
                    optionKey="i18nKey"
                /></div>
              <div>
                <CardLabel>
                  {t("CHB_VENUE_NAME_LABEL")}
                  <span className="astericColor"> *</span>
                  <div onClick={handleViewReportClick} className={`chb-venue-report-btn ${isMobile ? "mobile-pos" : ""}`}>
                    <InfoIcon />
                  </div>
                </CardLabel>
                <div className="chb-date-range-filter-wrapper">
                <Dropdown
                    t={t}
                    option={venuenames}
                    className="form-field chb-wizard-dropdown"
                    selected={venueName}
                    select={(selected) => {
                        setVenueNames(selected);
                        setVenueCode("");
                        setSlots("");
                    }}
                    placeholder={t("CHB_VENUE_NAME_PLACEHOLDER")}
                    optionKey="i18nKey"
                  />
                {showDetails &&(
                <VenueDetails venueData={venueName} setShowDetails={setShowDetails} t={t}/>
                )}
                </div></div>
              <div><CardLabel>{t("CHB_HALL_CODE_LABEL")}<span className="astericColor"> *</span></CardLabel>
                <Dropdown
                    t={t}
                    option={venuecode}
                    className="form-field chb-wizard-dropdown"
                    selected={venueCode}
                    select={setVenueCode}
                    placeholder={t("CHB_HALL_CODE_PLACEHOLDER")}
                    optionKey="i18nKey"
                /></div>
            </div>
            {/* Keep booking dates and time slots together. */}
            <div className="chb-search-fields">
              <div ref={dateControl}><CardLabel>{t("CHB_VENUE_DATE_LABEL")}<span className="astericColor"> *</span></CardLabel>
                <DateRangeFilter
                  t={t}
                  value={bookingDate}
                  maxDays={3}
                  setShowToast={setShowToast}
                  onChange={(range) => {
                    setBookingDate(range);
                  }}
                /></div>
              <div ref={slotControl}><CardLabel>{t("CHB_VENUE_SLOTS")}<span className="astericColor"> *</span></CardLabel>
                <Dropdown
                    t={t}
                    option={timeSlotOptions}
                    className="form-field chb-wizard-dropdown"
                    selected={slots}
                    select={setSlots}
                    placeholder={t("CHB_VENUE_SLOTS_PLACEHOLDER")}
                    optionKey="i18nKey"
                /></div>
            </div>
            <div className="chb-flow-actions">
              <small>{t("CHB_SELECT_AVAILABLE_DATE")}</small>
              <button type="button" className="chb-flow-primary" onClick={handleSearch}><span className="chb-flow-search-icon" aria-hidden="true"><SearchIconSvg /></span>{t("ES_COMMON_SEARCH")}</button>
            </div>
          </div>
        </SectionAccordion>
        {/* Display the results heading only after a search response. */}
        {showTable && <>
          <div className="chb-flow-actions chb-flow-results"><div className="chb-venue-section-heading" role="heading" aria-level={2}><CardSectionHeader>{t("CHB_AVAILABLE_BOOKINGS")}</CardSectionHeader></div>
            <small>{t("CHB_AVAILABLE_DATE_COUNT", { count: data.filter((row) => row.isAvailable).length })}</small>
          </div>
          {/* Keep the original bookings table, including booked rows, whenever the service returns results. */}
          {data.length ? <>
            <Card className="chb-chbsearch-hall-card">
              <ApplicationTable
                t={t}
                data={data}
                columns={enhancedColumns}
                getCellProps={() => ({ style: { minWidth: "140px", padding: "20px", fontSize: "16px" } })}
                isPaginationRequired={false}
                totalRecords={data.length}
              />
            </Card>
            <div className="chb-flow-actions chb-flow-panel">
              <div><strong>{t("CHB_SELECTED_DATE_COUNT", { count: bookingSlotDetails.length })}</strong>
                <small>{bookingSlotDetails.map((row) => row.bookingDate).join(", ")}</small></div>
              <SubmitBar className="chb-flow-primary" onSubmit={handleBookClick} disabled={!bookingSlotDetails.length} label={t("VENUE_BOOK")} />
            </div>
            {/* Reserve the empty state for a response with zero rows. */}
          </> : <Card className="chb-flow-card chb-flow-empty">
            <span className="chb-flow-number" aria-hidden="true">×</span>
            <div className="chb-venue-section-heading" role="heading" aria-level={2}><CardSectionHeader>{t("CHB_NO_AVAILABILITY")}</CardSectionHeader></div>
            <CardText className="p">{t("CHB_TRY_ANOTHER_DATE_OR_SLOT")}</CardText>
            <div className="chb-flow-actions chb-flow-panel">
              <SubmitBar
                className="chb-flow-primary"
                onSubmit={() => dateControl.current?.querySelector(".select")?.click()}
                label={t("CHB_CHANGE_DATE")}
              />
              <SubmitBar
                className="chb-flow-button"
                onSubmit={() => slotControl.current?.querySelector("input, button, [tabindex]")?.focus()}
                label={t("CHB_CHANGE_SLOT")}
              />
            </div>
          </Card>}
        </>}
            {showToast && (
                <Toast
                error={showToast.error}
                warning={showToast.warning}
                label={t(showToast.label)}
                onClose={() => {
                    setShowToast(null);
                }}
                />
            )}
            {showModal && (
                <BookingPopup
                t={t}
                closeModal={() => setShowModal(null)}  // Close modal when "BACK" is clicked
                actionCancelOnSubmit={() => setShowModal(null)}  // Close modal when "BACK" is clicked
                onSubmit={() => {
                    goNext(showModal);  // Ensure action is called only when submitting
                    setShowModal(null);  // Close modal after action
                }}
                setExistingDataSet={setExistingDataSet}
                searchData={showModal}
                tenantId={tenantId}
                />
            )}
    </React.Fragment>
    )
};

export default VenueSearch;
