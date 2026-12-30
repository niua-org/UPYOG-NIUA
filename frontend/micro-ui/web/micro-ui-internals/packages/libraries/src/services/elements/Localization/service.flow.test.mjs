/**
 * Flow checks for LocalizationService cache + i18next behaviour (mirrors service.js logic).
 */
import assert from "node:assert/strict";

const LOCALE_LIST = (locale) => `Locale.${locale}.List`;
const LOCALE_MODULE = (locale, module) => `Locale.${locale}.${module}`;

const storage = new Map();
const i18nResources = {};

const LocalizationStore = {
  getCaheData: (key) => storage.get(key),
  setCacheData: (key, value) => storage.set(key, value),
  getList: (locale) => LocalizationStore.getCaheData(LOCALE_LIST(locale)) || [],
  get: (locale, modules) => {
    const storedModules = LocalizationStore.getList(locale);
    const newModules =
      modules.length === 0 ? [] : modules.filter((module) => !storedModules.includes(module));
    const modulesToRead = modules.length === 0 ? storedModules : modules;
    const messages = [];
    modulesToRead.forEach((module) => {
      if (storedModules.includes(module)) {
        messages.push(...(LocalizationStore.getCaheData(LOCALE_MODULE(locale, module)) || []));
      }
    });
    return [newModules, messages];
  },
  updateResources: (locale, messages) => {
    i18nResources[locale] = messages.reduce((acc, item) => {
      acc[item.code] = item.message;
      return acc;
    }, {});
  },
};

function seedLocale(locale, moduleMessages) {
  const modules = Object.keys(moduleMessages);
  LocalizationStore.setCacheData(LOCALE_LIST(locale), modules);
  modules.forEach((module) => {
    LocalizationStore.setCacheData(LOCALE_MODULE(locale, module), moduleMessages[module]);
  });
}

async function getLocale({ modules = [], locale = "en_IN" }) {
  const requestedModules = modules
    .map((module) => (module == null ? "" : String(module).trim()))
    .filter((module) => module.length > 0);
  const [newModules, messages] = LocalizationStore.get(locale, requestedModules);
  assert.equal(newModules.length, 0, "API should be skipped when everything is cached");
  LocalizationStore.updateResources(locale, messages);
  return messages;
}

seedLocale("hi_IN", {
  rainmaker: [{ code: "HI_HELLO", message: "Namaste", module: "rainmaker" }],
  common: [{ code: "HI_BTN", message: "OK", module: "common" }],
});

const reloaded = await getLocale({ modules: [], locale: "hi_IN" });
assert.equal(reloaded.length, 2);
assert.equal(i18nResources.hi_IN.HI_HELLO, "Namaste");

const partial = await getLocale({ modules: ["rainmaker"], locale: "hi_IN" });
assert.equal(partial.length, 1);
assert.equal(i18nResources.hi_IN.HI_HELLO, "Namaste");

console.log("Localization service flow tests passed");