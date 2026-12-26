import { MultiLink } from "@nudmcdgnpm/digit-ui-react-components";
import React, { useRef, useState } from "react";

/**
 * Renders the application downloads using the shared MultiLink menu.
 * @param {Object} props Menu options and translated trigger label.
 * @param {{label: string, onClick: Function}[]} props.options Available downloads.
 * @param {string} props.label Trigger text.
 * @returns {React.ReactElement|null} Download menu when downloads are available.
 */
export default function SVDetailsDownload({ options, label }) {
  const [open, setOpen] = useState(false);
  const container = useRef(null);
  const trigger = useRef(null);
  Digit.Hooks.useClickOutside(container, () => setOpen(false), open);

  if (!options.length) return null;

  const closeAndFocus = () => {
    setOpen(false);
    trigger.current?.focus();
  };

  return (
    <div className="sv-details-download" ref={container} onKeyDown={(event) => {
      if (event.key === "Escape" && open) {
        event.stopPropagation();
        closeAndFocus();
      }
    }}>
      <MultiLink
        downloadBtnClassName="sv-details-download-trigger"
        downloadOptionsClassName="sv-details-download-options"
        onHeadClick={() => setOpen((previous) => !previous)}
        displayOptions={open}
        icon={<span aria-hidden="true" />}
        label={<button ref={trigger} type="button" aria-expanded={open}>{label}</button>}
        options={options.map(({ label: optionLabel, onClick }) => ({
          label: <button type="button">{optionLabel}</button>,
          onClick: () => {
            closeAndFocus();
            onClick();
          },
        }))}
      />
    </div>
  );
}
