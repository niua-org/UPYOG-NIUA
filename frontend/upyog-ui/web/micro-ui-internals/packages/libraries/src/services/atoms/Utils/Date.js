import { format, toDate } from "date-fns";

export const ConvertTimestampToDate = (timestamp, dateFormat = "d-MMM-yyyy") => {
  return timestamp ? format(toDate(timestamp), dateFormat) : null;
};

/**
 * Formats a date of birth for display as dd-mm-yyyy, for example 15-05-1995.
 * Accepts an epoch, yyyy-mm-dd, dd/mm/yyyy, or dd-mm-yyyy.
 * @param {number|string|null|undefined} dob
 * @returns {string}
 */
export const formatDobDisplay = (dob) => {
  if (dob === null || dob === undefined || dob === "") return "";
  const raw = String(dob).trim();
  const dayFirst = raw.match(/^(\d{2})[-/](\d{2})[-/](\d{4})$/);
  if (dayFirst) {
    const [, day, month, year] = dayFirst;
    return isCalendarDate(year, month, day) ? `${day}-${month}-${year}` : "";
  }
  const yearFirst = raw.match(/^(\d{4})-(\d{2})-(\d{2})/);
  if (yearFirst) {
    const [, year, month, day] = yearFirst;
    return isCalendarDate(year, month, day) ? `${day}-${month}-${year}` : "";
  }
  if (!/^-?\d+$/.test(raw)) return "";
  const epoch = Number(raw);
  if (Number.isNaN(epoch) || epoch <= 0) return "";
  const parsed = new Date(epoch);
  if (Number.isNaN(parsed.getTime())) return "";
  const day = String(parsed.getDate()).padStart(2, "0");
  const month = String(parsed.getMonth() + 1).padStart(2, "0");
  return `${day}-${month}-${parsed.getFullYear()}`;
};

const isCalendarDate = (year, month, day) => {
  const y = Number(year);
  const m = Number(month);
  const d = Number(day);
  const probe = new Date(y, m - 1, d);
  return probe.getFullYear() === y && probe.getMonth() === m - 1 && probe.getDate() === d;
};

export const ConvertEpochToDate = (dateEpoch) => {
  if (dateEpoch == null || dateEpoch == undefined || dateEpoch == "") {
    return "NA";
  }
  const dateFromApi = new Date(dateEpoch);
  let month = dateFromApi.getMonth() + 1;
  let day = dateFromApi.getDate();
  let year = dateFromApi.getFullYear();
  month = (month > 9 ? "" : "0") + month;
  day = (day > 9 ? "" : "0") + day;
  return `${day}/${month}/${year}`;
};

export const ConvertEpochToTimeInHours = (dateEpoch) => {
  if (dateEpoch == null || dateEpoch == undefined || dateEpoch == "") {
    return "NA";
  }
  const dateFromApi = new Date(dateEpoch);
  let hour = dateFromApi.getHours();
  let min = dateFromApi.getMinutes();
  let period = hour > 12 ? "PM" : "AM";
  hour = hour > 12 ? hour - 12 : hour;
  hour = (hour > 9 ? "" : "0") + hour;
  min = (min > 9 ? "" : "0") + min;
  return `${hour}:${min} ${period}`;
};
