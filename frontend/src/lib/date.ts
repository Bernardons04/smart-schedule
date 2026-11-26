/**
 * Date and Time utilities for SmartSchedule.
 * Canonical timezone is 'America/Sao_Paulo'.
 * All conversions and presentations must honor this timezone regardless of device locale/time zone.
 */

export const SAO_PAULO_TZ = "America/Sao_Paulo";

/**
 * Formats an ISO UTC instant string into a human-readable format in America/Sao_Paulo timezone.
 */
export function formatInSaoPaulo(
  isoString: string | null | undefined,
  options?: Intl.DateTimeFormatOptions
): string {
  if (!isoString) return "-";
  try {
    const date = new Date(isoString);
    return new Intl.DateTimeFormat("pt-BR", {
      timeZone: SAO_PAULO_TZ,
      ...options,
    }).format(date);
  } catch {
    return "-";
  }
}

/**
 * Formats date and time: e.g. "26/11/2026 às 14:30"
 */
export function formatDateTimeSaoPaulo(isoString: string | null | undefined): string {
  if (!isoString) return "-";
  return formatInSaoPaulo(isoString, {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

/**
 * Formats time only: e.g. "14:30"
 */
export function formatTimeSaoPaulo(isoString: string | null | undefined): string {
  if (!isoString) return "-";
  return formatInSaoPaulo(isoString, {
    hour: "2-digit",
    minute: "2-digit",
  });
}

/**
 * Formats date only: e.g. "26/11/2026"
 */
export function formatDateSaoPaulo(isoString: string | null | undefined): string {
  if (!isoString) return "-";
  return formatInSaoPaulo(isoString, {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
  });
}

/**
 * Converts a datetime-local input string ("YYYY-MM-DDTHH:mm") representing wall-clock time
 * in America/Sao_Paulo into an exact ISO UTC Instant string ("YYYY-MM-DDTHH:mm:ss.sssZ").
 *
 * Uses IANA timezone calculations to determine the exact offset for that specific date in America/Sao_Paulo.
 */
export function parseSaoPauloToIsoInstant(dateTimeLocalString: string): string {
  if (!dateTimeLocalString) {
    throw new Error("Invalid datetime-local string");
  }

  const [datePart, timePart] = dateTimeLocalString.split("T");
  const [yearStr, monthStr, dayStr] = datePart.split("-");
  const [hourStr, minuteStr] = timePart.split(":");

  const year = parseInt(yearStr, 10);
  const month = parseInt(monthStr, 10) - 1; // 0-based
  const day = parseInt(dayStr, 10);
  const hour = parseInt(hourStr, 10);
  const minute = parseInt(minuteStr, 10);

  // Approximate UTC date
  const guessUtc = new Date(Date.UTC(year, month, day, hour, minute));

  // Determine wall-clock time in America/Sao_Paulo for this UTC instant
  const dtf = new Intl.DateTimeFormat("en-US", {
    timeZone: SAO_PAULO_TZ,
    year: "numeric",
    month: "numeric",
    day: "numeric",
    hour: "numeric",
    minute: "numeric",
    second: "numeric",
    hour12: false,
  });

  const parts = dtf.formatToParts(guessUtc);
  const getPart = (type: string) => parseInt(parts.find((p) => p.type === type)?.value || "0", 10);

  const spYear = getPart("year");
  const spMonth = getPart("month") - 1;
  const spDay = getPart("day");
  const spHour = getPart("hour") % 24;
  const spMinute = getPart("minute");

  const spAsUtc = Date.UTC(spYear, spMonth, spDay, spHour, spMinute);
  const offsetMillis = guessUtc.getTime() - spAsUtc;

  // The exact UTC instant is guessUtc + offsetMillis
  const exactInstant = new Date(guessUtc.getTime() + offsetMillis);
  return exactInstant.toISOString();
}

/**
 * Formats an ISO Instant into a "YYYY-MM-DDTHH:mm" string for <input type="datetime-local" />
 * corresponding to wall-clock time in America/Sao_Paulo.
 */
export function toSaoPauloDateTimeLocal(isoString: string): string {
  const d = new Date(isoString);
  const dtf = new Intl.DateTimeFormat("en-US", {
    timeZone: SAO_PAULO_TZ,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hour12: false,
  });

  const parts = dtf.formatToParts(d);
  const getPart = (type: string) => parts.find((p) => p.type === type)?.value || "00";

  const year = getPart("year");
  const month = getPart("month");
  const day = getPart("day");
  const hour = getPart("hour") === "24" ? "00" : getPart("hour");
  const minute = getPart("minute");

  return `${year}-${month}-${day}T${hour}:${minute}`;
}
