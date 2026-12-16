import React from "react";
import GCApplicationDetails from "../citizen/GCApplicationDetails";

/**
 * ApplicationDetails Component (Employee)
 *
 * Reuses the unified GCApplicationDetails UI while enabling employee workflow actions
 * (`Take Action` modal/menu and employee fee collection).
 */
const ApplicationDetails = () => <GCApplicationDetails isEmployee={true} />;

export default ApplicationDetails;
