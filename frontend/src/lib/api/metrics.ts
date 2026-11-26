import { fetchWithAuth } from "./organizations";

export type MetricPeriod = "7d" | "30d" | "month";

export interface OperationalMetrics {
  pendingCompletionCount: number;
}

export interface DailyTimelinePoint {
  date: string;
  revenueCents: number;
  completedCount: number;
}

export interface TopServiceMetric {
  serviceId: string;
  serviceName: string;
  completedCount: number;
  revenueCents: number;
}

export interface StatusDistributionPoint {
  status: "CONFIRMED" | "COMPLETED" | "NO_SHOW" | "CANCELED";
  count: number;
  percentage: number;
}

export interface PeriodMetrics {
  key: MetricPeriod;
  startInclusive: string;
  endExclusive: string;
  totalRevenueCents: number;
  completedCount: number;
  totalBookings: number;
  noShowRate: number;
  cancellationRate: number;
  averageTicketCents: number;
  dailyTimeline: DailyTimelinePoint[];
  topServices: TopServiceMetric[];
  statusDistribution: StatusDistributionPoint[];
}

export interface OrganizationMetricsResponse {
  operational: OperationalMetrics;
  period: PeriodMetrics;
}

export interface GetMetricsFilters {
  period?: MetricPeriod;
  professionalId?: string;
}

/**
 * Fetches operational and period metrics for an organization.
 */
export async function getOrganizationMetrics(
  token: string,
  orgId: string,
  filters?: GetMetricsFilters
): Promise<OrganizationMetricsResponse> {
  const query = new URLSearchParams();
  if (filters?.period) {
    query.set("period", filters.period);
  }
  if (filters?.professionalId) {
    query.set("professionalId", filters.professionalId);
  }

  const queryString = query.toString();
  const endpoint = `/api/v1/organizations/${orgId}/metrics${queryString ? `?${queryString}` : ""}`;

  return fetchWithAuth(endpoint, token);
}
