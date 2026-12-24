import React from "react";
import { CardText, CloseSvg, Modal } from "../index";

/**
 * Reusable confirmation modal asking whether to update the citizen's saved profile
 * with the applicant details entered in the current application.
 *
 * - Clicking **Yes** triggers `onConfirm` (caller updates profile and submits without `applicant`).
 * - Clicking **No** triggers `onDecline` (caller submits application including the `applicant` object).
 * - Clicking the close (`X`) icon triggers `onClose`.
 *
 * ### Props
 * @param {Function} props.t - Translation function from `useTranslation()`.
 * @param {boolean} [props.open=true] - Controls whether the modal is rendered.
 * @param {string} [props.header="CORE_COMMON_PROFILE_UPDATE_HEADER"] - i18n key for the modal header.
 * @param {string} [props.message="CORE_COMMON_UPDATE_PROFILE_CONFIRM"] - i18n key for the confirmation prompt.
 * @param {string} [props.confirmLabel="CS_COMMON_YES"] - i18n key for the confirm button.
 * @param {string} [props.declineLabel="CS_COMMON_NO"] - i18n key for the decline button.
 * @param {Function} props.onConfirm - Callback invoked when the user clicks **Yes**.
 * @param {Function} props.onDecline - Callback invoked when the user clicks **No**.
 * @param {Function} props.onClose - Callback invoked when the user clicks the close icon.
 * @param {boolean} [props.isDisabled=false] - Disables modal actions while submitting/updating.
 * @param {string|null} [props.error=null] - Optional error message displayed inside the modal.
 * @param {Function} [props.setError] - Optional setter to clear the modal error message.
 *
 * ### Example
 * ```jsx
 * <ProfileUpdateConsentModal
 *   t={t}
 *   open={showConsentModal}
 *   header="EWASTE_TITLE_OWNER_DETAILS"
 *   message="CORE_COMMON_UPDATE_PROFILE_CONFIRM"
 *   onClose={() => setShowConsentModal(false)}
 *   onDecline={() => {
 *     setShowConsentModal(false);
 *     onSubmit({ updateProfileConsent: false });
 *   }}
 *   onConfirm={() => {
 *     setShowConsentModal(false);
 *     onSubmit({ updateProfileConsent: true });
 *   }}
 * />
 * ```
 */
const ProfileUpdateConsentModal = ({
  t,
  open = true,
  header = "CORE_COMMON_PROFILE_UPDATE_HEADER",
  message = "CORE_COMMON_UPDATE_PROFILE_CONFIRM",
  confirmLabel = "CS_COMMON_YES",
  declineLabel = "CS_COMMON_NO",
  onConfirm,
  onDecline,
  onClose,
  isDisabled = false,
  error = null,
  setError,
}) => {
  if (!open) return null;

  return (
    <Modal
      headerBarMain={t(header)}
      headerBarEnd={
        <div
          style={{ cursor: isDisabled ? "not-allowed" : "pointer" }}
          onClick={() => {
            if (isDisabled) return;
            if (setError) setError(null);
            if (onClose) onClose();
          }}
        >
          <CloseSvg />
        </div>
      }
      actionCancelLabel={t(declineLabel)}
      actionCancelOnSubmit={onDecline}
      actionSaveLabel={t(confirmLabel)}
      actionSaveOnSubmit={onConfirm}
      isDisabled={isDisabled}
      error={error}
      setError={setError}
    >
      <CardText>{t(message)}</CardText>
    </Modal>
  );
};

export default ProfileUpdateConsentModal;
