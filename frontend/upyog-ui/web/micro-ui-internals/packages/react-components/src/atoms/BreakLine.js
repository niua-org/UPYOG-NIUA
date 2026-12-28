import React from "react";

const BreakLine = ({ style = {} }) => {
  return <hr color="var(--border)" className="break-line" style={style}></hr>;
};

export default BreakLine;
