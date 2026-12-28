/**
 * ==============================================================================
 * SEMANTIC TEXT & SHADOW UTILITIES
 * ==============================================================================
 *
 * Generates `.text-<name>` utilities from `typography` in `tailwind.theme.json`
 * (font size / line height / weight per style) and `.shadow-card` from
 * `boxShadow.card`. Values come through `theme()`, so they resolve to
 * `var(--typography-<name>-font-size, <default>)` and follow runtime theme updates.
 * To change a size, edit the JSON (or the MDMS theme), not this file.
 * ==============================================================================
 */

const plugin = require("tailwindcss/plugin");

module.exports = plugin(function ({ addUtilities, theme }) {
  const typography = theme("typography") || {};

  const textUtilities = Object.fromEntries(
    Object.entries(typography).map(([name, style]) => [`.text-${name}`, style])
  );

  addUtilities({
    ...textUtilities,

    ".text-link": {
      textDecoration: "underline",
    },

    ".shadow-card": {
      boxShadow: theme("boxShadow.card"),
    },
  });
});
