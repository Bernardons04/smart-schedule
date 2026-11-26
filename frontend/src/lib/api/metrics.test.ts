import { describe, it, mock } from "node:test";
import assert from "node:assert/strict";
import { getOrganizationMetrics, OrganizationMetricsResponse } from "./metrics";

describe("metrics API client", () => {
  it("builds correct URL with period and professionalId and calls fetchWithAuth", async () => {
    const mockResponse: OrganizationMetricsResponse = {
      operational: { pendingCompletionCount: 2 },
      period: {
        key: "7d",
        startInclusive: "2026-11-20T03:00:00Z",
        endExclusive: "2026-11-27T03:00:00Z",
        totalRevenueCents: 15000,
        completedCount: 3,
        totalBookings: 5,
        noShowRate: 25.0,
        cancellationRate: 20.0,
        averageTicketCents: 5000,
        dailyTimeline: [
          { date: "2026-11-20", revenueCents: 5000, completedCount: 1 },
        ],
        topServices: [
          {
            serviceId: "s-1",
            serviceName: "Corte Tradicional",
            completedCount: 3,
            revenueCents: 15000,
          },
        ],
        statusDistribution: [
          { status: "COMPLETED", count: 3, percentage: 60.0 },
          { status: "NO_SHOW", count: 1, percentage: 20.0 },
          { status: "CANCELED", count: 1, percentage: 20.0 },
        ],
      },
    };

    let requestedUrl = "";
    let authHeader = "";

    globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
      requestedUrl = input.toString();
      authHeader = (init?.headers as Record<string, string>)?.["Authorization"] || "";
      return {
        ok: true,
        status: 200,
        json: async () => mockResponse,
      } as Response;
    }) as any;

    const result = await getOrganizationMetrics("mock-token", "org-123", {
      period: "7d",
      professionalId: "prof-abc",
    });

    assert.ok(requestedUrl.includes("/api/v1/organizations/org-123/metrics?period=7d&professionalId=prof-abc"));
    assert.equal(authHeader, "Bearer mock-token");
    assert.equal(result.operational.pendingCompletionCount, 2);
    assert.equal(result.period.totalRevenueCents, 15000);
    assert.equal(result.period.topServices[0].serviceName, "Corte Tradicional");
    assert.equal(result.period.topServices[0].completedCount, 3);
  });

  it("omits query parameters when filters are not provided", async () => {
    let requestedUrl = "";

    globalThis.fetch = (async (input: RequestInfo | URL) => {
      requestedUrl = input.toString();
      return {
        ok: true,
        status: 200,
        json: async () => ({ operational: { pendingCompletionCount: 0 } }),
      } as Response;
    }) as any;

    await getOrganizationMetrics("mock-token", "org-123");
    assert.equal(requestedUrl.endsWith("/api/v1/organizations/org-123/metrics"), true);
  });
});
