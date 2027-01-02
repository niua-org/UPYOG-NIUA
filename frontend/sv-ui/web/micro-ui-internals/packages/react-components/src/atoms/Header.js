import React from "react";

/**
 * Renders a page title with the shared header typography.
 * @param {Object} props Header props.
 * @param {React.ReactNode} props.children Title content.
 * @param {string} [props.id] Element ID for accessible associations.
 * @param {React.CSSProperties} [props.styles] Additional inline styles. The component sets its own font size and family.
 * @returns {React.ReactElement} The rendered header element.
 */
const Header = (props) => {
  return <header {...(props.id ? { id: props.id } : {})} className="h1" style={props.styles ? {...props.styles, fontSize:"32px", fontFamily:"Roboto Condensed"} : {fontSize : "32px", fontFamily:"Roboto Condensed"}}>{props.children}</header>;
};

export default Header;
