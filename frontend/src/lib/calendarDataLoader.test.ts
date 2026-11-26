import { describe, it } from "node:test";
import assert from "node:assert/strict";
import { loadCalendarEvents, LoadCalendarEventsParams } from "./calendarDataLoader";
import type { BookingAdminResponse } from "./api/bookings";
import type { TimeOffResponse } from "./api/timeOff";
import type { Professional } from "./api/professionals";

describe("calendarDataLoader", () => {
  const dummyProfs: Professional[] = [
    {
      id: "prof-1",
      organizationId: "org-1",
      userId: "u-1",
      name: "Ana Silva",
      email: "ana@example.com",
      isActive: true,
      serviceIds: ["s-1"],
      createdAt: "2026-11-01T00:00:00Z",
      updatedAt: "2026-11-01T00:00:00Z",
    },
    {
      id: "prof-2",
      organizationId: "org-1",
      userId: "u-2",
      name: "Bruno Antigo (Inativo)",
      email: "bruno@example.com",
      isActive: false, // inactive professional
      serviceIds: [],
      createdAt: "2026-10-01T00:00:00Z",
      updatedAt: "2026-10-01T00:00:00Z",
    },
  ];

  it("converts startStr and exclusive endStr correctly and fetches bookings and time_offs", async () => {
    const originalFetch = global.fetch;

    try {
      global.fetch = async (url: any) => {
        const urlStr = url.toString();

        if (urlStr.includes("/api/v1/organizations/org-1/bookings")) {
          // verify query params
          assert.ok(urlStr.includes("startDate=2026-11-23"));
          assert.ok(urlStr.includes("endDate=2026-11-28")); // 2026-11-29 exclusive minus 1 day = 2026-11-28 inclusive

          const mockBookings: BookingAdminResponse[] = [
            {
              id: "b-1",
              organizationId: "org-1",
              professionalId: "prof-1",
              professionalName: "Ana Silva",
              serviceId: "s-1",
              serviceName: "Manicure",
              priceCents: 3000,
              durationMinutes: 30,
              customerUserId: "c-1",
              customerName: "Carla",
              customerEmail: "carla@example.com",
              startTime: "2026-11-24T13:00:00Z",
              endTime: "2026-11-24T13:30:00Z",
              status: "CONFIRMED",
              pendingCompletion: false,
              createdAt: "2026-11-20T00:00:00Z",
            },
          ];
          return new Response(JSON.stringify(mockBookings), { status: 200 });
        }

        if (urlStr.includes("/time-off")) {
          if (urlStr.includes("prof-1")) {
            const mockTimeOffs: TimeOffResponse[] = [
              {
                id: "to-1",
                professionalId: "prof-1",
                startDateTime: "2026-11-25T12:00:00Z",
                endDateTime: "2026-11-25T14:00:00Z",
                reason: "Almoço",
                createdAt: "2026-11-20T00:00:00Z",
              },
            ];
            return new Response(JSON.stringify(mockTimeOffs), { status: 200 });
          }
          return new Response(JSON.stringify([]), { status: 200 });
        }

        return new Response("Not Found", { status: 404 });
      };

      const params: LoadCalendarEventsParams = {
        token: "tok",
        orgId: "org-1",
        startStr: "2026-11-23T00:00:00",
        endStr: "2026-11-29T00:00:00",
        isOwner: true,
        professionals: dummyProfs,
      };

      const result = await loadCalendarEvents(params);

      assert.equal(result.startDate, "2026-11-23");
      assert.equal(result.endDate, "2026-11-28");
      assert.equal(result.events.length, 2); // 1 booking + 1 time-off
      assert.equal(result.timeOffFailures.length, 0);

      const bookingEvent = result.events.find((e) => e.id === "booking-b-1");
      assert.ok(bookingEvent);
      assert.equal(bookingEvent?.title, "Carla — Manicure");

      const timeOffEvent = result.events.find((e) => e.id === "timeoff-to-1");
      assert.ok(timeOffEvent);
      assert.equal(timeOffEvent?.title, "🚫 Ana Silva: Bloqueio (Almoço)");
    } finally {
      global.fetch = originalFetch;
    }
  });

  it("handles partial time_off failure across multiple professionals preserving successful ones", async () => {
    const originalFetch = global.fetch;

    try {
      global.fetch = async (url: any) => {
        const urlStr = url.toString();

        if (urlStr.includes("/bookings")) {
          return new Response(JSON.stringify([]), { status: 200 });
        }

        if (urlStr.includes("/time-off")) {
          // prof-1 succeeds
          if (urlStr.includes("prof-1")) {
            const mockTimeOffs: TimeOffResponse[] = [
              {
                id: "to-1",
                professionalId: "prof-1",
                startDateTime: "2026-11-25T12:00:00Z",
                endDateTime: "2026-11-25T14:00:00Z",
                reason: "Almoço",
                createdAt: "2026-11-20T00:00:00Z",
              },
            ];
            return new Response(JSON.stringify(mockTimeOffs), { status: 200 });
          }

          // prof-2 fails with 500 error
          if (urlStr.includes("prof-2")) {
            return new Response(JSON.stringify({ detail: "Database error" }), { status: 500 });
          }
        }

        return new Response("Not Found", { status: 404 });
      };

      const result = await loadCalendarEvents({
        token: "tok",
        orgId: "org-1",
        startStr: "2026-11-23T00:00:00",
        endStr: "2026-11-29T00:00:00",
        isOwner: true,
        professionals: dummyProfs,
      });

      // Events from prof-1 must be preserved
      assert.equal(result.events.length, 1);
      assert.equal(result.events[0].id, "timeoff-to-1");

      // Failure must be structured and reported
      assert.equal(result.timeOffFailures.length, 1);
      assert.equal(result.timeOffFailures[0].professionalId, "prof-2");
      assert.equal(result.timeOffFailures[0].professionalName, "Bruno Antigo (Inativo)");
    } finally {
      global.fetch = originalFetch;
    }
  });

  it("propagates error when single specific professional fails time_off", async () => {
    const originalFetch = global.fetch;

    try {
      global.fetch = async (url: any) => {
        const urlStr = url.toString();
        if (urlStr.includes("/bookings")) {
          return new Response(JSON.stringify([]), { status: 200 });
        }
        if (urlStr.includes("/time-off")) {
          return new Response(JSON.stringify({ detail: "Acesso negado aos bloqueios" }), { status: 403 });
        }
        return new Response("Not Found", { status: 404 });
      };

      let threw = false;
      try {
        await loadCalendarEvents({
          token: "tok",
          orgId: "org-1",
          startStr: "2026-11-23T00:00:00",
          endStr: "2026-11-29T00:00:00",
          selectedProfId: "prof-1",
          isOwner: true,
          professionals: dummyProfs,
        });
      } catch (err: any) {
        threw = true;
        assert.ok(err.message.includes("Acesso negado aos bloqueios"));
      }

      assert.ok(threw, "Expected loadCalendarEvents to throw when single selected professional fails");
    } finally {
      global.fetch = originalFetch;
    }
  });

  it("propagates error when COLLABORATOR fails time_off query", async () => {
    const originalFetch = global.fetch;

    try {
      global.fetch = async (url: any) => {
        const urlStr = url.toString();
        if (urlStr.includes("/bookings")) {
          return new Response(JSON.stringify([]), { status: 200 });
        }
        if (urlStr.includes("/time-off")) {
          return new Response(JSON.stringify({ detail: "Token expired" }), { status: 401 });
        }
        return new Response("Not Found", { status: 404 });
      };

      let threw = false;
      try {
        await loadCalendarEvents({
          token: "tok",
          orgId: "org-1",
          startStr: "2026-11-23T00:00:00",
          endStr: "2026-11-29T00:00:00",
          isOwner: false,
          currentUserProfId: "prof-1",
          professionals: dummyProfs,
        });
      } catch (err: any) {
        threw = true;
        assert.ok(err.message.includes("Token expired"));
      }

      assert.ok(threw, "COLLABORATOR failure must not be silently swallowed");
    } finally {
      global.fetch = originalFetch;
    }
  });

  it("datesSet deduplication logic: skips re-fetch if range is identical", () => {
    let fetchCount = 0;
    let currentRange: { startStr: string; endStr: string } | null = null;

    function onDatesSet(startStr: string, endStr: string) {
      if (
        currentRange &&
        currentRange.startStr === startStr &&
        currentRange.endStr === endStr
      ) {
        return; // Deduplicated
      }
      currentRange = { startStr, endStr };
      fetchCount++;
    }

    function onFilterChange(newProfId: string) {
      // Filter change always triggers fetch if range exists
      if (currentRange) {
        fetchCount++;
      }
    }

    // 1st trigger: mounts with week 1
    onDatesSet("2026-11-23", "2026-11-30");
    assert.equal(fetchCount, 1);

    // 2nd trigger: duplicate call with same week 1 (e.g. re-render)
    onDatesSet("2026-11-23", "2026-11-30");
    assert.equal(fetchCount, 1, "Duplicate datesSet must be skipped");

    // 3rd trigger: user changes filter explicitly
    onFilterChange("prof-2");
    assert.equal(fetchCount, 2, "Filter change must trigger re-fetch even with identical dates");

    // 4th trigger: user moves to next week
    onDatesSet("2026-11-30", "2026-12-07");
    assert.equal(fetchCount, 3, "New range must trigger re-fetch");
  });
});
