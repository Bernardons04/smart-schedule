import type { EventInput } from "@fullcalendar/core";
import { getOrganizationBookings, BookingAdminResponse, BookingFilters } from "./api/bookings";
import { listTimeOffs, TimeOffResponse } from "./api/timeOff";
import { Professional } from "./api/professionals";
import {
  bookingToCalendarEvent,
  timeOffToCalendarEvent,
  convertCalendarRangeToApiDates,
  getProfessionalColor,
} from "./calendarEvents";

export interface LoadCalendarEventsParams {
  token: string;
  orgId: string;
  startStr: string;
  endStr: string;
  selectedProfId?: string; // empty string or undefined = all
  isOwner: boolean;
  currentUserProfId?: string;
  professionals: Professional[];
}

export interface TimeOffFailureInfo {
  professionalId: string;
  professionalName: string;
  error: unknown;
}

export interface CalendarDataLoaderResult {
  events: EventInput[];
  startDate: string;
  endDate: string;
  /** List of professionals whose time_off queries failed. Empty when all succeed. */
  timeOffFailures: TimeOffFailureInfo[];
}

/**
 * Loads bookings and time_offs for the visible calendar window,
 * strictly observing the inclusive/exclusive date contract, RBAC rules,
 * and reporting structured time_off failures without silent suppression.
 */
export async function loadCalendarEvents(
  params: LoadCalendarEventsParams
): Promise<CalendarDataLoaderResult> {
  const {
    token,
    orgId,
    startStr,
    endStr,
    selectedProfId,
    isOwner,
    currentUserProfId,
    professionals,
  } = params;

  // 1. Convert FullCalendar window (startStr inclusive, endStr exclusive) to API inclusive dates
  const { startDate, endDate } = convertCalendarRangeToApiDates(startStr, endStr);

  // 2. Prepare booking filters based on role and selection
  const bookingFilters: BookingFilters = {
    startDate,
    endDate,
  };

  // If a specific professional is selected (or if user is COLLABORATOR), filter by prof
  if (selectedProfId) {
    bookingFilters.professionalId = selectedProfId;
  } else if (!isOwner && currentUserProfId) {
    bookingFilters.professionalId = currentUserProfId;
  }

  // 3. Determine which professionals' time_offs need to be queried
  let profsForTimeOff: Professional[] = [];
  if (selectedProfId) {
    const found = professionals.find((p) => p.id === selectedProfId);
    profsForTimeOff = found ? [found] : [{ id: selectedProfId, name: "Profissional" } as Professional];
  } else if (!isOwner) {
    const found = currentUserProfId ? professionals.find((p) => p.id === currentUserProfId) : undefined;
    if (found) {
      profsForTimeOff = [found];
    } else if (currentUserProfId) {
      profsForTimeOff = [{ id: currentUserProfId, name: "Meu Perfil" } as Professional];
    }
  } else {
    // OWNER with "Todos os profissionais" selected: query all known professionals (active and inactive)
    profsForTimeOff = professionals;
  }

  // 4. Fetch bookings and time_offs in parallel with structured failure tracking
  const bookingsPromise = getOrganizationBookings(token, orgId, bookingFilters);

  const timeOffPromises = profsForTimeOff.map(async (prof) => {
    try {
      const data = await listTimeOffs(token, orgId, prof.id);
      return {
        success: true as const,
        profName: prof.name,
        timeOffs: data || [],
      };
    } catch (err: unknown) {
      return {
        success: false as const,
        profId: prof.id,
        profName: prof.name,
        error: err,
      };
    }
  });

  const [bookings, timeOffResults] = await Promise.all([
    bookingsPromise,
    Promise.all(timeOffPromises),
  ]);

  // If a single specific professional was requested (or COLLABORATOR) and failed, throw immediately
  const failures: TimeOffFailureInfo[] = [];
  const successfulEvents: EventInput[] = [];

  for (const res of timeOffResults) {
    if (res.success) {
      for (const to of res.timeOffs) {
        successfulEvents.push(timeOffToCalendarEvent(to, res.profName));
      }
    } else {
      failures.push({
        professionalId: res.profId,
        professionalName: res.profName,
        error: res.error,
      });
    }
  }

  // If single professional target failed (either COLLABORATOR or OWNER single filter), propagate the error
  if (profsForTimeOff.length === 1 && failures.length === 1) {
    const err = failures[0].error;
    if (err instanceof Error) {
      throw err;
    }
    throw new Error(`Erro ao carregar bloqueios de ${failures[0].professionalName}.`);
  }

  // 5. Convert bookings to FullCalendar EventInput with professional color
  const profIndexMap = new Map<string, number>();
  professionals.forEach((p, idx) => profIndexMap.set(p.id, idx));

  const bookingEvents = (bookings || []).map((booking) => {
    const profIdx = profIndexMap.get(booking.professionalId);
    const colorScheme = getProfessionalColor(booking.professionalId, profIdx);
    return bookingToCalendarEvent(booking, colorScheme);
  });

  return {
    events: [...bookingEvents, ...successfulEvents],
    startDate,
    endDate,
    timeOffFailures: failures,
  };
}
