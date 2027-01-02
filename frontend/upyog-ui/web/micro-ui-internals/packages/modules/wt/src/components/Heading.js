/**
 * @fileoverview Renders a WT section heading.
 * @module wt/components/Heading
 */
// this component is made to export Heading in bookingpopup file
import React from 'react';

/**
 * Renders a WT section heading.
 * @returns {JSX.Element} The rendered WT module UI.
 */
const Heading = React.memo(({ t }) => {
  return <h1 className="heading-m">{t("MY_BOOKINGS")}</h1>;
});

export default Heading;
