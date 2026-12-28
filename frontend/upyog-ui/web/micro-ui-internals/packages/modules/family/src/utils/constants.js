/**
 * All the constants used in the Profile Module are defined here. 
 * These are shared across EditProfile, EditAddress, EditDocuments and ProfileDetails.
 */

export const AADHAAR_LENGTH = 12;
export const FAMILY_ID_LENGTH = 13;
export const OTP_LENGTH = 6;

export const PROFILE_ROUTES = {
  DETAILS: "/upyog-ui/citizen/profile/profile-details",
  FAMILY_JOINED: "/upyog-ui/citizen/family/family-joined",
  FOUND_FAMILY: "/upyog-ui/citizen/family/found-family",
  PROFILE_JOIN_EXISTING_FAMILY: "/upyog-ui/citizen/family/join-family",
  PROFILE_CREATE_FAMILY: "/upyog-ui/citizen/family/create-family",
  FAMILY_MEMBER_ADDED: "/upyog-ui/citizen/family/family-member-added",
  ADD_FAMILY_MEMBER: "/upyog-ui/citizen/family/add-family-member",
  FAMILY_CREATED: "/upyog-ui/citizen/family/family-created",
  FAMILY_CREATED_ACKNOWLEDGEMENT: "/upyog-ui/citizen/family/family-created",
  FAMILY_JOINED_ACKNOWLEDGEMENT: "/upyog-ui/citizen/family/family-joined",
  FAMILY_SUMMARY: "/upyog-ui/citizen/family/family-summary",
};

// Create Family → Profile step: option codes (see casteOptions / speciallyAbledOptions in CreateProfile) that decide whether a proof upload is shown
export const DEFAULT_CASTE = "General";
export const SPECIALLY_ABLED_YES = "Yes";

export const getFamilyIdLength = (value = "") => value.replace(/-/g, "").length;