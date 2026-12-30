import React, { useEffect, useId, useRef } from "react";
import { SubmitBar } from "@nudmcdgnpm/digit-ui-react-components";
import { demandPayloadData } from "../utils";

/**
 *  Developed for renew feature , when click on renew button this pop-up will render and 
 * show two buttons, Proceed with payment and Proceed with editing application 
 * and then the user can redirected accordingly
 * 
 * TODO:- Need to create New Payload for Renewal and send it when Create demand API will call
 * 
 */

const RenewPopup = ({ t, closeModal, application }) => {
    const mutation = Digit.Hooks.sv.useCreateDemand();
    const navigate = Digit.Hooks.useCustomNavigate();

    const dialogRef = useRef(null);
    const titleId = useId();

    useEffect(() => {
        const dialog = dialogRef.current;
        dialog.showModal();
        return () => dialog.close();
    }, []);

    const proceedWithApplication = () => navigate("/sv-ui/citizen/sv/renew-application/info");

    const proceedWithPayment = () => {
        try {
            mutation.mutate(demandPayloadData(application));
        } catch (error) {
            console.error("Error creating renewal demand:", error);
        }
        navigate("/sv-ui/citizen/sv/renew-application/check/makePayment");
    };

    return (
        <dialog ref={dialogRef} className="sv-citizen-dialog" aria-labelledby={titleId} onCancel={closeModal}>
            <div className="sv-citizen-dialog-header">
                <h2 id={titleId}>{t("SV_WANT_TO_EDIT")}</h2>
                <button type="button" className="sv-citizen-dialog-close" aria-label={t("CS_COMMON_CLOSE")} onClick={closeModal}>×</button>
            </div>
            <div className="sv-citizen-dialog-body">
                <div className="sv-citizen-actions">
                    <SubmitBar label={t("SV_YES_PROCEED_WITH_APPLICATION")} onSubmit={proceedWithApplication} />
                    <SubmitBar label={t("SV_NO_PROCEED_PAYEMNT")} onSubmit={proceedWithPayment} />
                </div>
            </div>
        </dialog>
    );
};

export default RenewPopup;
