// import React from "react";

// const CardText = (props) => {
//   return (
//     <p className={`card-text ${props.disable && "disabled"} ${props?.className ? props?.className : ""}`} style={props.style}>
//       {props.children}
//     </p>
//   );
// };

// export default CardText;

import React from "react";

/**
 * Reusable component for displaying card text.
 *
 * @param {Object} props - Component properties.
 * @param {React.ReactNode} props.children - Content to be displayed.
 * @param {string} [props.className] - Additional CSS classes.
 * @param {boolean} [props.disable] - Applies the disabled CSS class.
 * @param {React.CSSProperties} [props.style] - Custom inline styles.
 * @param {string} [props.data-status] - Optional status attribute.
 * @param {string} [props.title] - Optional tooltip text.
 * @param {boolean|string} [props.aria-hidden] - Optional accessibility attribute.
 * @returns {React.ReactElement} The rendered card text component.
 */
const CardText = (props) => {
  return (
    <p
      className={`card-text ${props.disable && "disabled"} ${props?.className ? props?.className : ""}`}
      style={props.style}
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
    </p>
  );
};

export default CardText;