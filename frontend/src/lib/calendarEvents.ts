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
 * Palette of distinct colors for professionals.
 * Inspired by modern scheduling UIs with soft, accessible tones.
 * Each entry has:
 * - bg: soft, pastel background
 * - border: harmonious tone for subtle border or accents
 * - text: dark readable text on light pastel backgrounds
 */
export interface ProfessionalColorScheme {
  bg: string;
  border: string;
  text: string;
}

export const PROFESSIONAL_PALETTE: ProfessionalColorScheme[] = [
  { bg: "#5EB5A6", border: "#429B8C", text: "#0D3832" }, // Menta / Ciano escuro
  { bg: "#E28268", border: "#CF6A4F", text: "#421B11" }, // Coral / Terracota
  { bg: "#D8A33A", border: "#BE8B26", text: "#422E06" }, // Dourado / Mostarda
  { bg: "#7A9EE6", border: "#5E85D4", text: "#142954" }, // Azul suave
  { bg: "#A284D8", border: "#8B69C7", text: "#2E1C52" }, // Lavanda / Roxo
  { bg: "#65B889", border: "#499E6F", text: "#103820" }, // Verde sálvia
  { bg: "#D979A0", border: "#BF5E86", text: "#48152B" }, // Rosa queimado
  { bg: "#E59866", border: "#CC7A42", text: "#472109" }, // Pêssego / Âmbar
];

/**
 * Resolves a deterministic color scheme for a professional purely from their ID.
 * Eliminates list-index dependency so that legend and events always match consistently,
 * including historical bookings of deactivated/removed professionals.
 */
export function getProfessionalColor(
  professionalId?: string | null
): ProfessionalColorScheme {
  if (!professionalId) {
    return PROFESSIONAL_PALETTE[0];
  }

  // Stable 32-bit FNV-1a inspired string hash
  let hash = 2166136261;
  for (let i = 0; i < professionalId.length; i++) {
    hash ^= professionalId.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  const index = Math.abs(hash >>> 0) % PROFESSIONAL_PALETTE.length;
  return PROFESSIONAL_PALETTE[index];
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
  backgroundColor: "#202830",
  borderColor: "#374151",
  textColor: "#9CA3AF",
} as const;

/**
 * Converts a BookingAdminResponse DTO into a FullCalendar EventInput.
 * When professionalColor is provided or booking.professionalId exists, the event will use the professional's distinct color.
 */
export function bookingToCalendarEvent(
  booking: BookingAdminResponse,
  colorScheme?: ProfessionalColorScheme
): EventInput {
  // Always resolve professional color deterministically if not explicitly passed
  const effectiveColorScheme = colorScheme || (booking.professionalId ? getProfessionalColor(booking.professionalId) : undefined);

  const bg = effectiveColorScheme ? effectiveColorScheme.bg : (BOOKING_STATUS_STYLES[booking.status]?.backgroundColor || "#0F5257");
  const border = effectiveColorScheme ? effectiveColorScheme.border : (BOOKING_STATUS_STYLES[booking.status]?.borderColor || "#0F5257");
  const text = effectiveColorScheme ? effectiveColorScheme.text : (BOOKING_STATUS_STYLES[booking.status]?.textColor || "#FFFFFF");

  // Title displays customer and service. If pending completion, prepend indicator.
  const pendingPrefix = booking.pendingCompletion ? "⚠️ " : "";
  const title = `${pendingPrefix}${booking.customerName} — ${booking.serviceName}`;

  return {
    id: `booking-${booking.id}`,
    title,
    start: booking.startTime,
    end: booking.endTime,
    backgroundColor: bg,
    borderColor: border,
    textColor: text,
    classNames: ["fc-booking-event"],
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
    classNames: ["fc-timeoff-event"],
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
