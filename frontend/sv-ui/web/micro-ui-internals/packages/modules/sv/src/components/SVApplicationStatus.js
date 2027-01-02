import React from "react";
import { CardText } from "@nudmcdgnpm/digit-ui-react-components";

/**
 * Displays an application status using the shared SV Inbox badge styles.
 * @param {Object} props Badge props.
 * @param {string} [props.status] Application status code.
 * @param {function(string): string} props.t Translates the status code.
 * @returns {React.ReactElement|string} The badge or an em dash for a missing status.
 */
export default function SVApplicationStatus({ status, t }) {
  if (!status) return "—";
  const label = t(status);
  return (
    <CardText className="sv-inbox-status" data-status={status} title={label}>
      <CardText as="span" className="sv-inbox-status-dot" aria-hidden="true" />
      <CardText as="span" className="sv-inbox-status-label">{label}</CardText>
    </CardText>
  );
}
