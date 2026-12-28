import React from "react";

// Use native disclosure behavior for collapsible sections and a plain heading area for static panels.
const SectionAccordion = ({ summary, children, collapsible = true, open, headerClassName, ...sectionProps }) => {
  if (!collapsible) {
    return (
      <section {...sectionProps}>
        <div className={headerClassName}>{summary}</div>
        {children}
      </section>
    );
  }

  return (
    <details {...sectionProps} open={open}>
      <summary className={headerClassName}>{summary}</summary>
      {children}
    </details>
  );
};

export default SectionAccordion;
