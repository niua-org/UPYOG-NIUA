import React from "react";

/**
 * Renders a link-styled label with caller-provided classes.
 * @param {Object} props Label props.
 * @param {React.ReactNode} props.children Label content.
 * @param {string} [props.className] Additional CSS classes.
 * @param {React.MouseEventHandler<HTMLLabelElement>} [props.onClick] Click handler.
 * @param {React.CSSProperties} [props.style] Inline styles supported by existing callers.
 * @returns {React.ReactElement} The link-styled label.
 */
const LinkLabel = (props) => {
  return (
    <label className={["link-label", props.className].filter(Boolean).join(" ")} onClick={props.onClick} style={props.style}>
      {props.children}
    </label>
  );
};

export default LinkLabel;
