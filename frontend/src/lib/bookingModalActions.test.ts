import { describe, it } from "node:test";
import assert from "node:assert/strict";
import {
  sanitizePhoneForWhatsApp,
  buildWhatsAppLink,
  evaluateBookingActions,
} from "./bookingModalActions";
import type { BookingAdminResponse } from "./api/bookings";

describe("bookingModalActions", () => {
  const baseBooking: BookingAdminResponse = {
    id: "b-1",
    organizationId: "org-1",
    professionalId: "prof-1",
    professionalName: "Ana Silva",
    serviceId: "s-1",
    serviceName: "Corte de Cabelo",
    priceCents: 5000,
    durationMinutes: 45,
    customerUserId: "c-1",
    customerName: "Mariana Costa",
    customerEmail: "mariana@example.com",
    customerPhone: "+55 (11) 98765-4321",
    startTime: "2026-11-26T14:00:00Z",
    endTime: "2026-11-26T14:45:00Z",
    status: "CONFIRMED",
    pendingCompletion: false,
    createdAt: "2026-11-20T00:00:00Z",
  };

  describe("sanitizePhoneForWhatsApp", () => {
    it("strips all non-digit characters including plus, spaces, dashes and parentheses", () => {
      assert.equal(sanitizePhoneForWhatsApp("+55 (11) 98765-4321"), "5511987654321");
      assert.equal(sanitizePhoneForWhatsApp("+5511987654321"), "5511987654321");
      assert.equal(sanitizePhoneForWhatsApp("(21) 9999-8888"), "2199998888");
    });
  });

  describe("buildWhatsAppLink", () => {
    it("builds valid wa.me link with encoded contextual message when phone exists", () => {
      const link = buildWhatsAppLink(baseBooking);
      assert.ok(link);
      assert.ok(link.startsWith("https://wa.me/5511987654321?text="));
      assert.ok(link.includes(encodeURIComponent("Mariana Costa")));
      assert.ok(link.includes(encodeURIComponent("Corte de Cabelo")));
    });

    it("returns null when customerPhone is null, undefined, or empty", () => {
      assert.equal(buildWhatsAppLink({ ...baseBooking, customerPhone: null }), null);
      assert.equal(buildWhatsAppLink({ ...baseBooking, customerPhone: undefined }), null);
      assert.equal(buildWhatsAppLink({ ...baseBooking, customerPhone: "   " }), null);
    });
  });

  describe("evaluateBookingActions", () => {
    it("allows OWNER to complete only after endTime, noShow after startTime, and cancel anytime while CONFIRMED", () => {
      // 1. Before startTime (e.g. 13:30)
      const beforeStart = new Date("2026-11-26T13:30:00Z");
      const actionsBefore = evaluateBookingActions(baseBooking, true, undefined, beforeStart);
      assert.equal(actionsBefore.canComplete, false);
      assert.equal(actionsBefore.canNoShow, false);
      assert.equal(actionsBefore.canCancel, true);

      // 2. Between startTime and endTime (e.g. 14:15)
      const during = new Date("2026-11-26T14:15:00Z");
      const actionsDuring = evaluateBookingActions(baseBooking, true, undefined, during);
      assert.equal(actionsDuring.canComplete, false);
      assert.equal(actionsDuring.canNoShow, true);
      assert.equal(actionsDuring.canCancel, true);

      // 3. After endTime (e.g. 15:00)
      const afterEnd = new Date("2026-11-26T15:00:00Z");
      const actionsAfter = evaluateBookingActions(baseBooking, true, undefined, afterEnd);
      assert.equal(actionsAfter.canComplete, true);
      assert.equal(actionsAfter.canNoShow, true);
      assert.equal(actionsAfter.canCancel, true);
    });

    it("allows COLLABORATOR to act on their own booking, but forbids on another professional's booking", () => {
      const afterEnd = new Date("2026-11-26T15:00:00Z");

      // Assigned to prof-1, user is prof-1 -> allowed
      const ownActions = evaluateBookingActions(baseBooking, false, "prof-1", afterEnd);
      assert.equal(ownActions.canComplete, true);
      assert.equal(ownActions.canNoShow, true);
      assert.equal(ownActions.canCancel, true);

      // Assigned to prof-1, user is prof-2 -> completely forbidden
      const otherActions = evaluateBookingActions(baseBooking, false, "prof-2", afterEnd);
      assert.equal(otherActions.canComplete, false);
      assert.equal(otherActions.canNoShow, false);
      assert.equal(otherActions.canCancel, false);
    });

    it("forbids any operational actions if status is terminal (COMPLETED, NO_SHOW, CANCELED)", () => {
      const afterEnd = new Date("2026-11-26T15:00:00Z");

      for (const terminalStatus of ["COMPLETED", "NO_SHOW", "CANCELED"] as const) {
        const terminalBooking: BookingAdminResponse = {
          ...baseBooking,
          status: terminalStatus,
        };
        const actions = evaluateBookingActions(terminalBooking, true, undefined, afterEnd);
        assert.equal(actions.canComplete, false);
        assert.equal(actions.canNoShow, false);
        assert.equal(actions.canCancel, false);
      }
    });

    it("canNoShow is true and canComplete is false when now === startTime (exact boundary)", () => {
      // startTime = 2026-11-26T14:00:00Z — the >= boundary must be inclusive
      const exactStart = new Date("2026-11-26T14:00:00Z");
      const actions = evaluateBookingActions(baseBooking, true, undefined, exactStart);
      assert.equal(actions.canNoShow, true, "canNoShow should be true at exactly startTime");
      assert.equal(actions.canComplete, false, "canComplete should be false at exactly startTime (before endTime)");
      assert.equal(actions.canCancel, true);
    });

    it("canNoShow and canComplete are both true when now === endTime (exact boundary)", () => {
      // endTime = 2026-11-26T14:45:00Z — both >= boundaries must be inclusive
      const exactEnd = new Date("2026-11-26T14:45:00Z");
      const actions = evaluateBookingActions(baseBooking, true, undefined, exactEnd);
      assert.equal(actions.canNoShow, true, "canNoShow should be true at exactly endTime");
      assert.equal(actions.canComplete, true, "canComplete should be true at exactly endTime");
      assert.equal(actions.canCancel, true);
    });
  });
});
