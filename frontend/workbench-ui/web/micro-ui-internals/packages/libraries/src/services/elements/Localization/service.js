import Urls from "../../atoms/urls";
import { PersistantStorage } from "../../atoms/Utils/Storage";
import i18next from "i18next";
import { Request } from "../../atoms/Utils/Request";
import { ApiCacheService } from "../../atoms/ApiCacheService";

const LOCALE_LIST = (locale) => `Locale.${locale}.List`;
const LOCALE_ALL_LIST = () => `Locale.List`;
const LOCALE_MODULE = (locale, module) => `Locale.${locale}.${module}`;

const TransformArrayToObj = (traslationList) => {
  return traslationList.reduce(
    // eslint-disable-next-line
    (obj, item) => ((obj[item.code] = item.message), obj),
    {}
  );
};

const getUnique = (arr) => {
  return arr.filter((value, index, self) => self.indexOf(value) === index);
};

const LocalizationStore = {
  getCaheData: (key) => PersistantStorage.get(key),
  setCacheData: (key, value) => {
    const cacheSetting = ApiCacheService.getSettingByServiceUrl(Urls.localization);
    PersistantStorage.set(key, value, cacheSetting.cacheTimeInSecs);
  },
  getList: (locale) => LocalizationStore.getCaheData(LOCALE_LIST(locale)) || [],
  setList: (locale, namespaces) => LocalizationStore.setCacheData(LOCALE_LIST(locale), namespaces),
  getAllList: () => LocalizationStore.getCaheData(LOCALE_ALL_LIST()) || [],
  setAllList: (namespaces) => LocalizationStore.setCacheData(LOCALE_ALL_LIST(), namespaces),
  store: (locale, modules, messages) => {
    const AllNamespaces = LocalizationStore.getAllList();
    const Namespaces = LocalizationStore.getList(locale);
    modules.forEach((module) => {
      if (!Namespaces.includes(module)) {
        Namespaces.push(module);
        const moduleMessages = messages.filter((message) => message.module === module);
        LocalizationStore.setCacheData(LOCALE_MODULE(locale, module), moduleMessages);
      }
    });
    LocalizationStore.setCacheData(LOCALE_LIST(locale), Namespaces);
    LocalizationStore.setAllList(getUnique([...AllNamespaces, ...Namespaces]));
  },
  /**
   * @param {string} locale active locale
   * @param {string[]} modules module names to resolve; when empty, all modules cached for the locale are read
   * @returns {[string[], object[]]} modules still to fetch from the API, and cached messages to apply to i18next
   */
  get: (locale, modules) => {
    const storedModules = LocalizationStore.getList(locale);
    const newModules =
      modules.length === 0 ? [] : modules.filter((module) => !storedModules.includes(module));
    const modulesToRead = modules.length === 0 ? storedModules : modules;
    const messages = [];
    modulesToRead.forEach((module) => {
      if (storedModules.includes(module)) {
        const cached = LocalizationStore.getCaheData(LOCALE_MODULE(locale, module)) || [];
        messages.push(...cached);
      }
    });
    return [newModules, messages];
  },

  updateResources: (locale, messages) => {
    let locales = TransformArrayToObj(messages);
    i18next.addResources(locale, "translations", locales);
  },
};

export const LocalizationService = {
  /**
   * Loads translations for the given modules into i18next, fetching only modules not already cached locally.
   *
   * @param {{ modules?: string[], locale?: string, tenantId: string }} options search options
   * @returns {Promise<object[]>} messages applied to i18next for this request
   */
  getLocale: async ({ modules = [], locale = Digit.Utils.getDefaultLanguage(), tenantId }) => {
    if (locale.indexOf(Digit.Utils.getLocaleRegion()) === -1) {
      locale += Digit.Utils.getLocaleRegion();
    }
    const requestedModules = modules
      .map((module) => (module == null ? "" : String(module).trim()))
      .filter((module) => module.length > 0);
    const [newModules, messages] = LocalizationStore.get(locale, requestedModules);
    if (newModules.length > 0) {
      const data = await Request({ url: Urls.localization, params: { module: newModules.join(","), locale, tenantId }, useCache: false });
      messages.push(...data.messages);
      setTimeout(() => LocalizationStore.store(locale, newModules, data.messages), 100);
    }
    LocalizationStore.updateResources(locale, messages);
    return messages;
  },
  changeLanguage: (locale, tenantId) => {
    const modules = LocalizationStore.getList(locale);
    const allModules = LocalizationStore.getAllList();
    const uniqueModules = allModules.filter((module) => !modules.includes(module));
    LocalizationService.getLocale({ modules: uniqueModules, locale, tenantId });
    localStorage.setItem("Employee.locale", locale);
    localStorage.setItem("Citizen.locale", locale);
    Digit.SessionStorage.set("locale", locale);
    i18next.changeLanguage(locale);
  },
  updateResources: (locale = Digit.Utils.getDefaultLanguage(), messages) => {
    if (locale.indexOf(Digit.Utils.getLocaleRegion()) === -1) {
      locale += Digit.Utils.getLocaleRegion();
    }
    LocalizationStore.updateResources(locale, messages);
  },
};
