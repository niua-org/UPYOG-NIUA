// reducers/employeeFormReducer.js
import { SET_NDC_STEP, UPDATE_NDC_FORM, RESET_NDC_FORM } from "../actions/types";

const STORAGE_KEY = "NDC_FORM_STATE";

const emptyState = {
  step: 1,
  formData: {},
};

/**
 * Loads persisted NDC wizard state (`step` and `formData`) from `sessionStorage`.
 *
 * @returns {{ step: number, formData: Object }} Restored state or default empty state.
 */
const loadPersistedState = () => {
  try {
    const raw = typeof window !== "undefined" ? window.sessionStorage?.getItem(STORAGE_KEY) : null;
    if (raw) {
      const parsed = JSON.parse(raw);
      if (parsed && typeof parsed === "object") {
        return {
          step: parsed.step || 1,
          formData: parsed.formData && typeof parsed.formData === "object" ? parsed.formData : {},
        };
      }
    }
  } catch (e) {
    // Ignore storage read errors
  }
  return emptyState;
};

/**
 * Saves the current NDC wizard state to `sessionStorage`.
 *
 * @param {{ step: number, formData: Object }} state - Wizard state to persist.
 * @returns {void}
 */
const savePersistedState = (state) => {
  try {
    if (typeof window !== "undefined") {
      window.sessionStorage?.setItem(STORAGE_KEY, JSON.stringify(state));
    }
  } catch (e) {
    // Ignore storage quota/write errors
  }
};

/**
 * Clears persisted NDC wizard state from `sessionStorage`.
 *
 * @returns {void}
 */
const clearPersistedState = () => {
  try {
    if (typeof window !== "undefined") {
      window.sessionStorage?.removeItem(STORAGE_KEY);
    }
  } catch (e) {
    // Ignore storage remove errors
  }
};

const initialState = loadPersistedState();

/**
 * Redux reducer managing the multi-step NDC application wizard state (`step` and `formData`)
 * with `sessionStorage` persistence across browser refreshes.
 *
 * @param {{ step: number, formData: Object }} [state=initialState] - Current reducer state.
 * @param {Object} action - Dispatched Redux action.
 * @returns {{ step: number, formData: Object }} Updated reducer state.
 */
const NDCFormReducer = (state = initialState, action) => {
  switch (action.type) {
    case UPDATE_NDC_FORM: {
      const nextState = {
        ...state,
        formData: {
          ...state.formData,
          [action.payload.key]: action.payload.value,
        },
      };
      savePersistedState(nextState);
      return nextState;
    }
    case SET_NDC_STEP: {
      const nextState = {
        ...state,
        step: action.payload,
      };
      savePersistedState(nextState);
      return nextState;
    }
    case RESET_NDC_FORM:
      clearPersistedState();
      return emptyState;
    default:
      return state;
  }
};

export default NDCFormReducer;
