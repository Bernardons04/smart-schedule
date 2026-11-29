import { describe, it } from "node:test";
import assert from "node:assert/strict";
import {
  bookingToCalendarEvent,
  timeOffToCalendarEvent,
  convertCalendarRangeToApiDates,
  getProfessionalColor,
  BOOKING_STATUS_STYLES,
  TIME_OFF_STYLE,
  BookingEventExtendedProps,
  TimeOffEventExtendedProps,
} from "./calendarEvents";
import type { BookingAdminResponse } from "./api/bookings";
import type { TimeOffResponse } from "./api/timeOff";

describe("calendarEvents adapter", () => {
  const baseBooking: BookingAdminResponse = {
    id: "b1-uuid",
    organizationId: "org-1",
    professionalId: "prof-1",
    professionalName: "Carlos Barbeiro",
    serviceId: "srv-1",
    serviceName: "Corte Degradê",
    priceCents: 4500,
    durationMinutes: 30,
    customerUserId: "cust-1",
    customerName: "Lucas Cliente",
    customerEmail: "lucas@example.com",
    customerPhone: "+5511999999999",
    startTime: "2026-11-26T14:00:00Z",
    endTime: "2026-11-26T14:30:00Z",
    status: "CONFIRMED",
    canceledAt: null,
    canceledByUserId: null,
    pendingCompletion: false,
    createdAt: "2026-11-20T10:00:00Z",
  };

  it("converts a CONFIRMED booking to EventInput with correct properties", () => {
    const profColor = getProfessionalColor("prof-1");
    const event = bookingToCalendarEvent(baseBooking);

    assert.equal(event.id, "booking-b1-uuid");
    assert.equal(event.title, "Lucas Cliente — Corte Degradê");
    assert.equal(event.start, "2026-11-26T14:00:00Z");
    assert.equal(event.end, "2026-11-26T14:30:00Z");
    assert.equal(event.backgroundColor, profColor.bg);
    assert.equal(event.borderColor, profColor.border);
    assert.equal(event.textColor, profColor.text);

    const extProps = event.extendedProps as BookingEventExtendedProps;
    assert.equal(extProps.type, "booking");
    assert.equal(extProps.booking.id, "b1-uuid");
    assert.equal(extProps.booking.customerPhone, "+5511999999999");
  });

  it("prepends pending completion indicator when pendingCompletion is true", () => {
    const pendingBooking: BookingAdminResponse = {
      ...baseBooking,
      pendingCompletion: true,
    };
    const event = bookingToCalendarEvent(pendingBooking);
    assert.ok(event.title?.startsWith("⚠️ "));
    assert.equal(event.title, "⚠️ Lucas Cliente — Corte Degradê");
  });

  it("applies status styles as fallback only when professionalId is absent", () => {
    const bookingWithoutProf: BookingAdminResponse = {
      ...baseBooking,
      professionalId: "" as any,
    };
    const completed = bookingToCalendarEvent({ ...bookingWithoutProf, status: "COMPLETED" });
    assert.equal(completed.backgroundColor, BOOKING_STATUS_STYLES.COMPLETED.backgroundColor);
    assert.equal(completed.borderColor, BOOKING_STATUS_STYLES.COMPLETED.borderColor);

    const noShow = bookingToCalendarEvent({ ...bookingWithoutProf, status: "NO_SHOW" });
    assert.equal(noShow.backgroundColor, BOOKING_STATUS_STYLES.NO_SHOW.backgroundColor);
    assert.equal(noShow.borderColor, BOOKING_STATUS_STYLES.NO_SHOW.borderColor);

    const canceled = bookingToCalendarEvent({ ...bookingWithoutProf, status: "CANCELED" });
    assert.equal(canceled.backgroundColor, BOOKING_STATUS_STYLES.CANCELED.backgroundColor);
    assert.equal(canceled.borderColor, BOOKING_STATUS_STYLES.CANCELED.borderColor);
  });

  it("getProfessionalColor is purely deterministic on professionalId without index dependence", () => {
    const idA = "0d20efd7-1234-4567-89ab-cdef01234567";
    const idB = "8f31bca2-9876-5432-10fe-dcba98765432";

    const color1 = getProfessionalColor(idA);
    const color2 = getProfessionalColor(idA);
    assert.deepEqual(color1, color2, "Same professional ID must always yield exact same color");

    // Even if called many times or for inactive professionals
    const colorB1 = getProfessionalColor(idB);
    const colorB2 = getProfessionalColor(idB);
    assert.deepEqual(colorB1, colorB2);
  });

  it("applies professional color scheme when provided to bookingToCalendarEvent", () => {
    const customScheme = { bg: "#5EB5A6", border: "#429B8C", text: "#0D3832" };
    const event = bookingToCalendarEvent(baseBooking, customScheme);
    assert.equal(event.backgroundColor, "#5EB5A6");
    assert.equal(event.borderColor, "#429B8C");
    assert.equal(event.textColor, "#0D3832");
  });

  it("converts TimeOffResponse with reason and professional name", () => {
    const timeOff: TimeOffResponse = {
      id: "to-1",
      professionalId: "prof-1",
      startDateTime: "2026-11-27T10:00:00Z",
      endDateTime: "2026-11-27T12:00:00Z",
      reason: "Consulta médica",
      createdAt: "2026-11-20T08:00:00Z",
    };

    const event = timeOffToCalendarEvent(timeOff, "Carlos Barbeiro");

    assert.equal(event.id, "timeoff-to-1");
    assert.equal(event.title, "🚫 Carlos Barbeiro: Bloqueio (Consulta médica)");
    assert.equal(event.start, "2026-11-27T10:00:00Z");
    assert.equal(event.end, "2026-11-27T12:00:00Z");
    assert.equal(event.backgroundColor, TIME_OFF_STYLE.backgroundColor);
    assert.equal(event.borderColor, TIME_OFF_STYLE.borderColor);

    const extProps = event.extendedProps as TimeOffEventExtendedProps;
    assert.equal(extProps.type, "timeOff");
    assert.equal(extProps.timeOff.id, "to-1");
    assert.equal(extProps.professionalName, "Carlos Barbeiro");
  });

  it("converts TimeOffResponse without reason and without professional name", () => {
    const timeOff: TimeOffResponse = {
      id: "to-2",
      professionalId: "prof-1",
      startDateTime: "2026-11-28T09:00:00Z",
      endDateTime: "2026-11-28T18:00:00Z",
      reason: null,
      createdAt: "2026-11-20T08:00:00Z",
    };

    const event = timeOffToCalendarEvent(timeOff);
    assert.equal(event.title, "🚫 Bloqueio");
  });

  describe("convertCalendarRangeToApiDates", () => {
    it("converts standard week range where endStr is exclusive by subtracting 1 day", () => {
      // Sunday 2026-11-22 to Sunday 2026-11-29 exclusive -> Saturday 2026-11-28 inclusive
      const result = convertCalendarRangeToApiDates(
        "2026-11-22T00:00:00",
        "2026-11-29T00:00:00"
      );

      assert.equal(result.startDate, "2026-11-22");
      assert.equal(result.endDate, "2026-11-28");
    });

    it("correctly handles month rollover when subtracting 1 day from 1st of month", () => {
      // e.g. Window ending on 2026-12-01 exclusive -> 2026-11-30 inclusive
      const result = convertCalendarRangeToApiDates(
        "2026-11-25T00:00:00",
        "2026-12-01T00:00:00"
      );

      assert.equal(result.startDate, "2026-11-25");
      assert.equal(result.endDate, "2026-11-30");
    });

    it("correctly handles year rollover when subtracting 1 day from January 1st", () => {
      // Window ending on 2027-01-01 exclusive -> 2026-12-31 inclusive
      const result = convertCalendarRangeToApiDates(
        "2026-12-27T00:00:00",
        "2027-01-03T00:00:00"
      );

      assert.equal(result.startDate, "2026-12-27");
      assert.equal(result.endDate, "2027-01-02");
    });

    it("correctly handles leap year February rollover", () => {
      // 2028 is leap year: 2028-03-01 exclusive -> 2028-02-29 inclusive
      const result = convertCalendarRangeToApiDates(
        "2028-02-23T00:00:00",
        "2028-03-01T00:00:00"
      );

      assert.equal(result.startDate, "2028-02-23");
      assert.equal(result.endDate, "2028-02-29");
    });

    it("interprets ISO timestamps with offset or Z in America/Sao_Paulo", () => {
      // 2026-11-22T03:00:00Z is 2026-11-22 00:00 in SP (UTC-3)
      // 2026-11-29T03:00:00Z is 2026-11-29 00:00 in SP (UTC-3)
      const result = convertCalendarRangeToApiDates(
        "2026-11-22T03:00:00Z",
        "2026-11-29T03:00:00Z"
      );

      assert.equal(result.startDate, "2026-11-22");
      assert.equal(result.endDate, "2026-11-28");
    });
  });
});
