/**
 * ==============================================================================
 * TAILWIND CONFIGURATION & DYNAMIC THEME SYSTEM
 * ==============================================================================
 *
 * Reads design tokens from `tailwind.theme.json`, injects them into `:root` as
 * CSS custom properties, and maps Tailwind's `theme.extend` utilities to `var(--...)`
 * so runtime theme updates from MDMS update both Tailwind classes and SCSS.
 * ==============================================================================
 */

const plugin = require("tailwindcss/plugin");
const semanticPlugin = require("./tailwind.semantic");
const themeConfig = require("./tailwind.theme.json");
const {
  toCssTokenKey,
  extractThemeCssVariables,
  resolveColorMixVars,
  COLOR_MIX_PROBE,
} = require("./tailwind.theme.tokens.mjs");

const baseTheme = themeConfig.config.theme || {};
const rawExtend = baseTheme.extend || {};
const pageContainer = rawExtend.pageContainer || {};
const pageLayouts = Array.isArray(pageContainer.layouts) ? pageContainer.layouts : [];

/**
 * Maps a token subtree to `var(--varName, fallback)` so Tailwind utilities
 * respond to runtime CSS variable updates while keeping build-time fallbacks.
 */
const mapSectionToCssVars = (sectionObj, prefix) => {
  if (!sectionObj || typeof sectionObj !== "object") return {};
  const mapped = {};

  for (const [key, value] of Object.entries(sectionObj)) {
    if (value === null || value === undefined || value === "") continue;
    const tokenKey = toCssTokenKey(key);
    const nextPrefix = prefix ? `${prefix}-${tokenKey}` : `--${tokenKey}`;

    if (Array.isArray(value)) {
      mapped[key] = `var(${nextPrefix}, ${value.join(", ")})`;
    } else if (typeof value === "object") {
      mapped[key] = mapSectionToCssVars(value, nextPrefix);
    } else {
      mapped[key] = `var(${nextPrefix}, ${String(value)})`;
    }
  }

  return mapped;
};

const flattenColorsToVars = (colorsObj, prefix = "") => {
  const flat = {};
  if (!colorsObj || typeof colorsObj !== "object") return flat;

  for (const [key, val] of Object.entries(colorsObj)) {
    const newKey = prefix ? `${prefix}-${key}` : key;
    if (val && typeof val === "object") {
      Object.assign(flat, flattenColorsToVars(val, newKey));
    } else if (val !== null && val !== undefined && val !== "") {
      flat[newKey] = `var(--${toCssTokenKey(newKey)}, ${String(val)})`;
    }
  }
  return flat;
};

const dynamicExtend = {
  spacing: mapSectionToCssVars(rawExtend.spacing, "--spacing"),
  colors: mapSectionToCssVars(rawExtend.colors, ""),
  fontFamily: mapSectionToCssVars(rawExtend.fontFamily, "--font-family"),
  fontWeight: mapSectionToCssVars(rawExtend.fontWeight, "--weight"),
  fontSize: mapSectionToCssVars(rawExtend.fontSize, "--font-size"),
  borderRadius: mapSectionToCssVars(rawExtend.borderRadius, "--border-radius"),
  borderWidth: mapSectionToCssVars(rawExtend.borderWidth, "--border-width"),
  borderColor: {
    ...flattenColorsToVars(rawExtend.colors),
    ...mapSectionToCssVars(rawExtend.borderColor, "--border-color"),
  },
  boxShadow: mapSectionToCssVars(rawExtend.boxShadow, "--box-shadow"),
  typography: mapSectionToCssVars(rawExtend.typography, "--typography"),
  gridTemplateColumns: {
    ...(rawExtend.gridTemplateColumns || {}),
    ...Object.fromEntries(pageLayouts.map((layout) => [layout.key, layout.template])),
  },
  gap: {
    ...(rawExtend.gap || {}),
    "page-container": `var(--page-container-gap, ${pageContainer.gap || "16px"})`,
  },
};

const variablesPlugin = plugin(function ({ addBase }) {
  const rootVars = extractThemeCssVariables(rawExtend);
  addBase({
    ":root": rootVars,
    // Browsers without color-mix(): derived tokens (primary-50..900, primary-light/dark/darker)
    // fall back to the same colours computed from the default theme. At runtime Theme.js
    // recomputes them for the tenant's primary.main.
    [`@supports not (color: ${COLOR_MIX_PROBE})`]: {
      ":root": resolveColorMixVars(rootVars),
    },
  });
});

module.exports = {
  content: [
    "./src/**/*.{js,jsx,ts,tsx}",
    "./micro-ui-internals/packages/css/src/**/*.{scss,css}",
    "./micro-ui-internals/packages/react-components/src/**/*.{js,jsx,ts,tsx}",
    "./micro-ui-internals/packages/modules/*/src/**/*.{js,jsx,ts,tsx}",
    "./micro-ui-internals/packages/modules/*/*/src/**/*.{js,jsx,ts,tsx}",
  ],

  theme: {
    screens: baseTheme.screens || { dt: "780px" },
    extend: dynamicExtend,
  },

  plugins: [semanticPlugin, variablesPlugin],
};
