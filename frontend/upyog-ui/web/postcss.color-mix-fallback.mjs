/**
 * ==============================================================================
 * POSTCSS: static fallback for inline color-mix()
 * ==============================================================================
 *
 * Browsers without color-mix() drop the whole declaration, e.g.
 *   box-shadow: 0 4px 12px color-mix(in srgb, var(--primary-main) 25%, transparent);
 * This plugin inserts the same declaration with the colour computed from the default
 * theme right before it, so old browsers keep a sensible value while modern browsers
 * use the (theme-following) color-mix() line that comes after.
 *
 * Variable-level tokens (primary-50..900 ...) are handled separately by the
 * `@supports not (color: color-mix(...))` block from tailwind.config.js and by Theme.js.
 * ==============================================================================
 */

import fs from "node:fs";
import { extractThemeCssVariables, resolveColorMix } from "./tailwind.theme.tokens.mjs";

const themeJson = JSON.parse(fs.readFileSync(new URL("./tailwind.theme.json", import.meta.url), "utf8"));
const defaultVars = extractThemeCssVariables(themeJson.config.theme.extend);

const colorMixFallback = () => ({
  postcssPlugin: "color-mix-fallback",
  Declaration(decl) {
    // Custom properties are valid at parse time, so a static twin would not act as a fallback.
    if (decl.prop.startsWith("--") || !decl.value.includes("color-mix(")) return;
    // Already followed by/following a static twin? Skip, so repeated runs do not duplicate.
    if (decl.prev()?.type === "decl" && decl.prev().prop === decl.prop && !decl.prev().value.includes("color-mix(")) return;
    const fallback = resolveColorMix(decl.value, defaultVars);
    if (fallback === decl.value || fallback.includes("color-mix(")) return;
    decl.cloneBefore({ value: fallback });
  },
});
colorMixFallback.postcss = true;

export default colorMixFallback;
