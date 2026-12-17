import test from "node:test";
import assert from "node:assert/strict";
import { resolveColorMix, resolveColorMixVars, extractThemeCssVariables } from "../tailwind.theme.tokens.mjs";

test("resolveColorMix mixes a hex with white", () => {
  assert.equal(resolveColorMix("color-mix(in srgb, #000000 50%, white)"), "#808080");
});

test("resolveColorMix resolves var() operands from vars", () => {
  assert.equal(resolveColorMix("color-mix(in srgb, var(--primary-main) 100%, black)", { "--primary-main": "#2563eb" }), "#2563eb");
});

test("resolveColorMix resolves nested color-mix vars", () => {
  const vars = { "--a": "#ffffff", "--b": "color-mix(in srgb, var(--a) 50%, black)" };
  assert.equal(resolveColorMix("color-mix(in srgb, var(--b) 100%, white)", vars), "#808080");
});

test("resolveColorMix turns transparent mixes into rgba", () => {
  assert.equal(resolveColorMix("color-mix(in srgb, #ff0000 20%, transparent)"), "rgba(255, 0, 0, 0.2)");
});

test("resolveColorMix leaves unresolvable values untouched", () => {
  const v = "color-mix(in srgb, var(--missing) 50%, white)";
  assert.equal(resolveColorMix(v, {}), v);
});

test("resolveColorMixVars returns only resolvable color-mix entries", () => {
  const out = resolveColorMixVars({
    "--primary-main": "#000000",
    "--primary-50": "color-mix(in srgb, var(--primary-main) 50%, white)",
    "--bad": "color-mix(in srgb, var(--nope) 50%, white)",
  });
  assert.deepEqual(out, { "--primary-50": "#808080" });
});

test("extractThemeCssVariables flattens colors without a prefix", () => {
  const vars = extractThemeCssVariables({ colors: { primary: { main: "#2563eb" } } });
  assert.equal(vars["--primary-main"], "#2563eb");
});
