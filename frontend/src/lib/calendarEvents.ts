import type { EventInput } from "@fullcalendar/core";
import { DateTime } from "luxon";
import type { BookingAdminResponse } from "./api/bookings";
import type { TimeOffResponse } from "./api/timeOff";

export const SAO_PAULO_ZONE = "America/Sao_Paulo";

/**
 * Extended properties payload attached to booking events in FullCalendar.
 */
export interface BookingEventExtendedProps {
  type: "booking";
  booking: BookingAdminResponse;
}

/**
 * Extended properties payload attached to time-off events in FullCalendar.
 */
export interface TimeOffEventExtendedProps {
  type: "timeOff";
  timeOff: TimeOffResponse;
  professionalName?: string;
}

/**
 * Semantic style mapping aligned with project design tokens.
 */
export const BOOKING_STATUS_STYLES = {
  CONFIRMED: {
    backgroundColor: "#065f46", // emerald-800
    borderColor: "#10b981",     // emerald-500
    textColor: "#ecfdf5",       // emerald-50
  },
  COMPLETED: {
    backgroundColor: "#1e40af", // blue-800
    borderColor: "#3b82f6",     // blue-500
    textColor: "#eff6ff",       // blue-50
  },
  NO_SHOW: {
    backgroundColor: "#78350f", // amber-900
    borderColor: "#f59e0b",     // amber-500
    textColor: "#fffbeb",       // amber-50
  },
  CANCELED: {
    backgroundColor: "#27272a", // zinc-800
    borderColor: "#3f3f46",     // zinc-700
    textColor: "#71717a",       // zinc-500
  },
} as const;

export const TIME_OFF_STYLE = {
  backgroundColor: "#1c1917", // warm neutral stone-900 / dark zinc
  borderColor: "#44403c",     // stone-700
  textColor: "#a8a29e",       // stone-400
} as const;

/**
 * Converts a BookingAdminResponse DTO into a FullCalendar EventInput.
 */
export function bookingToCalendarEvent(booking: BookingAdminResponse): EventInput {
  const style = BOOKING_STATUS_STYLES[booking.status] || BOOKING_STATUS_STYLES.CONFIRMED;

  // Title displays customer and service. If pending completion, prepend indicator.
  const pendingPrefix = booking.pendingCompletion ? "⚠️ " : "";
  const title = `${pendingPrefix}${booking.customerName} — ${booking.serviceName}`;

  return {
    id: `booking-${booking.id}`,
    title,
    start: booking.startTime,
    end: booking.endTime,
    backgroundColor: style.backgroundColor,
    borderColor: style.borderColor,
    textColor: style.textColor,
    extendedProps: {
      type: "booking",
      booking,
    } satisfies BookingEventExtendedProps,
  };
}

/**
 * Converts a TimeOffResponse DTO into a FullCalendar EventInput.
 * Visual representation is distinctly neutral and indicates a period of unavailability.
 */
export function timeOffToCalendarEvent(
  timeOff: TimeOffResponse,
  professionalName?: string
): EventInput {
  const reasonText = timeOff.reason ? ` (${timeOff.reason})` : "";
  const profPrefix = professionalName ? `${professionalName}: ` : "";
  const title = `🚫 ${profPrefix}Bloqueio${reasonText}`;

  return {
    id: `timeoff-${timeOff.id}`,
    title,
    start: timeOff.startDateTime,
    end: timeOff.endDateTime,
    backgroundColor: TIME_OFF_STYLE.backgroundColor,
    borderColor: TIME_OFF_STYLE.borderColor,
    textColor: TIME_OFF_STYLE.textColor,
    extendedProps: {
      type: "timeOff",
      timeOff,
      professionalName,
    } satisfies TimeOffEventExtendedProps,
  };
}

/**
 * Converts FullCalendar's date range (where startStr is inclusive and endStr is exclusive)
 * into inclusive YYYY-MM-DD parameters required by the backend API.
 *
 * @param startStr Inclusive start ISO string from FullCalendar (e.g., "2026-11-23T00:00:00")
 * @param endStr Exclusive end ISO string from FullCalendar (e.g., "2026-11-30T00:00:00")
 * @returns Object with inclusive startDate and endDate in YYYY-MM-DD
 */
export function convertCalendarRangeToApiDates(
  startStr: string,
  endStr: string
): { startDate: string; endDate: string } {
  // startStr is inclusive: extract its wall-clock date in America/Sao_Paulo
  const startDate = DateTime.fromISO(startStr, { zone: SAO_PAULO_ZONE }).toISODate();

  // endStr is exclusive: subtract exactly 1 day in America/Sao_Paulo to get inclusive endDate
  const endDate = DateTime.fromISO(endStr, { zone: SAO_PAULO_ZONE })
    .minus({ days: 1 })
    .toISODate();

  if (!startDate || !endDate) {
    throw new Error(`Invalid calendar range strings: startStr="${startStr}", endStr="${endStr}"`);
  }

  return { startDate, endDate };
}
