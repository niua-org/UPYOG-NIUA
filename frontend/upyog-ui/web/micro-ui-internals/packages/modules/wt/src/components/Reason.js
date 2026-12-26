/**
 * @fileoverview Renders the reason field used by WT workflows.
 * @module wt/components/Reason
 */
import React from "react";

/**
 * Renders the reason field used by WT workflows.
 * @returns {JSX.Element} The rendered WT module UI.
 */
const Reason = ({ headComment, otherComment }) => (
  <div className="checkpoint-comments-wrap">
    <h4>{headComment}</h4>
    <p>{otherComment}</p>
  </div>
);

export default Reason;
