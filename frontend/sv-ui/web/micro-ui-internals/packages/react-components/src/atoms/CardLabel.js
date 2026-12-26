import React from "react";

/**
 * Renders the label for a card field as a level-two heading.
 * @param {Object} props Label props.
 * @param {React.ReactNode} props.children Label content.
 * @param {string} [props.className] Additional CSS classes.
 * @param {React.CSSProperties} [props.style] Inline styles.
 * @param {string} [props.id] Heading ID for accessible associations.
 * @returns {React.ReactElement} The card label heading.
 */
const CardLabel = (props) => {
  return (
    <h2 {...(props.id ? { id: props.id } : {})} className={`card-label ${props.className}`} style={props.style}>
      {props.children}
    </h2>
  );
};

export default CardLabel;
