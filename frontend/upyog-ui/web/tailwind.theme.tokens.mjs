/**
 * ==============================================================================
 * THEME TOKEN -> CSS VARIABLE NAMING (single source of truth)
 * ==============================================================================
 *
 * Turns the `extend` tree of `tailwind.theme.json` into CSS custom properties.
 * Used by BOTH:
 *   - `tailwind.config.js`                       (build time, emits `:root` defaults)
 *   - `libraries/.../services/elements/Theme.js` (runtime, applies the MDMS theme)
 *
 * Keep it dependency-free and side-effect-free. If the naming ever changes, it
 * changes here once, so build-time and runtime variable names cannot drift apart.
 * ==============================================================================
 */

/**
 * Convert camelCase / slash keys into valid CSS custom property segments.
 * Example: 'borderRadius' -> 'border-radius', '1/2' -> '1-2'
 */
export const toCssTokenKey = (str) =>
  String(str)
    .replace(/\//g, "-")
    .replace(/([a-z0-9]|(?=[A-Z]))([A-Z])/g, "$1-$2")
    .toLowerCase();

/**
 * CSS variable prefix for a top-level theme key (`colors` -> `""`, `fontWeight` -> `--weight`, others -> `--<kebab-key>`),
 * so the same naming is used by the Tailwind build and the runtime theme.
 *
 * @param {string} topLevelKey - Key under `theme.extend`
 * @returns {string} Prefix to put in front of the token name
 */
export const getRootVarPrefix = (topLevelKey) => {
  const tokenKey = toCssTokenKey(topLevelKey);
  if (tokenKey === "colors") return "";
  if (tokenKey === "font-weight") return "--weight";
  return `--${tokenKey}`;
};

/**
 * Recursively extracts design tokens from `extend` into CSS variables.
 * Skips object arrays (e.g. `pageContainer.layouts`) to avoid `[object Object]`.
 *
 * @param {Object} extendObj - The `config.theme.extend` object
 * @returns {Object} Map of CSS variable names to values
 */
export const extractThemeCssVariables = (extendObj) => {
  const vars = {};
  if (!extendObj || typeof extendObj !== "object") return vars;

  const traverse = (obj, prefix = "") => {
    for (const [key, value] of Object.entries(obj)) {
      if (value === null || value === undefined || value === "") continue;

      const tokenKey = toCssTokenKey(key);
      const currentPrefix = prefix ? `${prefix}-${tokenKey}` : getRootVarPrefix(key);

      if (Array.isArray(value)) {
        if (value.some((item) => item && typeof item === "object")) continue;
        const finalKey = currentPrefix.startsWith("--") ? currentPrefix : `--${currentPrefix}`;
        vars[finalKey] = value.join(", ");
      } else if (typeof value === "object") {
        traverse(value, currentPrefix);
      } else {
        const finalKey = currentPrefix.startsWith("--") ? currentPrefix : `--${currentPrefix}`;
        vars[finalKey] = String(value);
      }
    }
  };

  traverse(extendObj);
  return vars;
};

/* ==============================================================================
 * color-mix() FALLBACK (browsers without color-mix: Chrome < 111, Safari < 16.2,
 * Firefox < 113)
 * ==============================================================================
 * Derived tokens (primary-50..900, primary-light/dark/darker) are written as
 * `color-mix(in srgb, var(--primary-main) N%, white|black|transparent)` so they
 * follow `primary.main`. These helpers compute the same result statically so a
 * fallback can be emitted at build time and applied at runtime.
 */

const NAMED_COLORS = { white: [255, 255, 255], black: [0, 0, 0] };

const COLOR_MIX_RE =
  /color-mix\(\s*in\s+srgb\s*,\s*(var\(\s*--[\w-]+\s*\)|#[0-9a-fA-F]{3,6}|white|black)\s+([\d.]+)%\s*,\s*(white|black|transparent|#[0-9a-fA-F]{3,6})\s*\)/gi;

const toRgb = (color) => {
  const c = String(color).trim().toLowerCase();
  if (NAMED_COLORS[c]) return NAMED_COLORS[c];
  const m = /^#([0-9a-f]{3}|[0-9a-f]{6})$/.exec(c);
  if (!m) return null;
  const h = m[1].length === 3 ? [...m[1]].map((x) => x + x).join("") : m[1];
  return [0, 2, 4].map((i) => parseInt(h.slice(i, i + 2), 16));
};

const toHex = (rgb) => "#" + rgb.map((n) => Math.round(n).toString(16).padStart(2, "0")).join("");

/**
 * Replaces every `color-mix(in srgb, <color> P%, white|black|transparent|#hex)` in `value`
 * with a static colour. `var(--x)` operands are looked up in `vars`. Anything that cannot be
 * resolved is left untouched.
 */
export const resolveColorMix = (value, vars = {}, depth = 0) =>
  String(value).replace(COLOR_MIX_RE, (full, first, percent, second) => {
    let firstColor = first;
    const varMatch = /^var\(\s*(--[\w-]+)\s*\)$/.exec(first);
    if (varMatch) {
      const looked = vars[varMatch[1]];
      if (looked == null || depth > 5) return full;
      firstColor = resolveColorMix(looked, vars, depth + 1);
    }
    const a = toRgb(firstColor);
    if (!a) return full;
    const weight = parseFloat(percent) / 100;
    if (second.toLowerCase() === "transparent") {
      return weight >= 1 ? toHex(a) : `rgba(${a.join(", ")}, ${+weight.toFixed(3)})`;
    }
    const b = toRgb(second);
    if (!b) return full;
    return toHex(a.map((x, i) => x * weight + b[i] * (1 - weight)));
  });

/** Only the entries of `vars` that use color-mix(), resolved to static colours. */
export const resolveColorMixVars = (vars) => {
  const out = {};
  for (const [name, value] of Object.entries(vars)) {
    if (!String(value).includes("color-mix(")) continue;
    const resolved = resolveColorMix(value, vars);
    if (!resolved.includes("color-mix(")) out[name] = resolved;
  }
  return out;
};

/** Sample `color-mix()` value used to feature-detect browser support. @type {string} */
export const COLOR_MIX_PROBE = "color-mix(in srgb, red 50%, white)";

/**
 * Whether the current browser understands `color-mix()`. False outside a browser.
 *
 * @returns {boolean} True when `color-mix()` can be used in a colour value
 */
export const supportsColorMix = () =>
  typeof CSS !== "undefined" && typeof CSS.supports === "function" && CSS.supports("color", COLOR_MIX_PROBE);
