import React from "react";

/**
 * Reusable button atom supporting either plain `text` or custom JSX `children` and `className` overrides.
 *
 * @param {Object} props Component props.
 * @param {React.ReactNode} [props.text] Text label when `children` is omitted.
 * @param {React.ReactNode} [props.children] Custom button content.
 * @param {Function} [props.onClick] Click handler.
 * @param {boolean} [props.selected] Applies selected styling when no custom `className` is passed.
 * @param {string} [props.className] Optional CSS class override.
 * @returns {React.ReactElement} Button element.
 */
const CustomButton = ({ text, children, onClick, selected, className, ...rest }) => {
  return (
    <button tabIndex="0" type="button" className={className || (selected ? "customBtn-selected" : "customBtn")} onClick={onClick}
    {...rest}
    >
      {children ?? text}
    </button>
  );
};

export default CustomButton;
