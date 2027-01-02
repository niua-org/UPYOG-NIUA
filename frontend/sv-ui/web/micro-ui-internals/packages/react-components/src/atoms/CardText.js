import React from "react";

/**
 * Reusable component for displaying card text.
 *
 * @param {Object} props - Component properties.
 * @param {"p"|"span"} [props.as="p"] Element to render. Use a span for inline text.
 * @param {React.ReactNode} props.children - Content to be displayed.
 * @param {string} [props.className] - Additional CSS classes.
 * @param {boolean} [props.disable] - Applies the disabled CSS class.
 * @param {React.CSSProperties} [props.style] - Custom inline styles.
 * @param {string} [props.data-status] - Optional status attribute.
 * @param {string} [props.title] - Optional tooltip text.
 * @param {boolean|string} [props.aria-hidden] - Optional accessibility attribute.
 * @param {string} [props.role] Accessible role forwarded to the rendered element.
 * @returns {React.ReactElement} The rendered card text component.
 */
const CardText = (props) => {
  const Element = props.as ?? "p";
  return (
    <Element
      className={`card-text ${props.disable && "disabled"} ${props?.className ? props?.className : ""}`}
      style={props.style}
      {...(props.role != null && { role: props.role })}
      {...(props["data-status"] !== undefined && {
        "data-status": props["data-status"],
      })}
      {...(props.title !== undefined && {
        title: props.title,
      })}
      {...(props["aria-hidden"] !== undefined && {
        "aria-hidden": props["aria-hidden"],
      })}
    >
      {props.children}
    </Element>
  );
};

export default CardText;
