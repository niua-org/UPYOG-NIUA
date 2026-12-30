import React from "react";
import { useTranslation } from "react-i18next";
import { useLocation } from "react-router-dom";
import { BreadCrumb } from "@nudmcdgnpm/digit-ui-react-components";
import { PROFILE_ROUTES } from "../utils/constants";

/**
 * ProfileBreadCrumb Component
 * 
 * Standard UPYOG Breadcrumb component for Citizen Profile module.
 * Dynamically constructs and renders breadcrumbs for Create Family and Join Family flows.
 */
const ProfileBreadCrumb = () => {
  const { t } = useTranslation();
  const location = useLocation();
  const searchParams = new URLSearchParams(location.search);
  const flow = searchParams.get("flow");

  const pathname = location.pathname;
  const isJoinFlow = pathname.includes("join-family") || pathname.includes("found-family") || flow === "join";
  const isCreateFlow =
    (pathname.includes("create-family") && flow !== "join") ||
    pathname.includes("family-member-added") ||
    pathname.includes("add-family-member") ||
    pathname.includes("family-member-verified");

  // Sub-step identification for active breadcrumb states
  const isCreateFamilyBase = pathname.includes("create-family") && flow !== "join";
  const isFamilyMemberAdded = pathname.includes("family-member-added");
  const isAddFamilyMember = pathname.includes("add-family-member");
  const isFamilyMemberVerified = pathname.includes("family-member-verified");

  const isJoinFamilyBase = pathname.includes("join-family");
  const isFoundFamily = pathname.includes("found-family");
  const isJoinFamilyCreate = pathname.includes("create-family") && flow === "join";

  const crumbs = [
    {
      path: "/upyog-ui/citizen",
      content: t("ES_COMMON_HOME", "Home"),
      show: true,
    },
    {
      path: PROFILE_ROUTES.DETAILS,
      content: t("CORE_COMMON_PROFILE", "Profile"),
      show: true,
    },
    // --- CREATE FAMILY FLOW CRUMBS ---
    {
      path: isCreateFamilyBase ? null : `${PROFILE_ROUTES.PROFILE_CREATE_FAMILY}/profileDetails`,
      content: t("PROFILE_CREATE_FAMILY", "Create Family"),
      show: isCreateFlow,
    },
    {
      path: isAddFamilyMember || isFamilyMemberVerified ? PROFILE_ROUTES.FAMILY_MEMBER_ADDED : null,
      content: t("FAMILY_MEMBER_ADDED_TITLE", "Family Members"),
      show: isFamilyMemberAdded || isAddFamilyMember || isFamilyMemberVerified,
    },
    {
      path: null,
      content: t("PROFILE_ADD_NEW_MEMBER", "Add Member"),
      show: isAddFamilyMember,
    },
    {
      path: null,
      content: t("FAMILY_MEMBER_VERIFIED", "Member Verified"),
      show: isFamilyMemberVerified,
    },
    // --- JOIN FAMILY FLOW CRUMBS ---
    {
      path: isJoinFamilyBase ? null : PROFILE_ROUTES.PROFILE_JOIN_EXISTING_FAMILY,
      content: t("PROFILE_JOIN_EXISTING_FAMILY", "Join Existing Family"),
      show: isJoinFlow,
    },
    {
      path: isJoinFamilyCreate ? PROFILE_ROUTES.FOUND_FAMILY : null,
      content: t("PROFILE_FOUND_FAMILY", "Family Details"),
      show: isFoundFamily || isJoinFamilyCreate,
    },
    {
      path: null,
      content: t("PROFILE_MEMBER_DETAILS", "Member Details"),
      show: isJoinFamilyCreate,
    },
  ];

  // Filtering visible crumbs guarantees the last visible item renders with standard black active color
  const visibleCrumbs = crumbs.filter((crumb) => crumb.show);

  return <BreadCrumb crumbs={visibleCrumbs} />;
};

export default ProfileBreadCrumb;