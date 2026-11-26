import { fetchWithAuth } from "./organizations";

export interface CreateBookingInput {
  professionalId: string;
  serviceId: string;
  startTime: string; // ISO Instant
  customerPhone?: string;
}

export interface BookingResponse {
  id: string;
  organizationId: string;
  professionalId: string;
  serviceId: string;
  customerUserId: string;
  startTime: string;
  endTime: string;
  status: "CONFIRMED" | "COMPLETED" | "NO_SHOW" | "CANCELED";
  priceCentsSnapshot: number;
  serviceNameSnapshot: string;
  durationMinutesSnapshot: number;
  canceledAt?: string | null;
  canceledByUserId?: string | null;
  createdAt: string;
}

export interface CustomerBookingResponse {
  id: string;
  organizationId: string;
  organizationName: string;
  organizationSlug: string;
  professionalId: string;
  professionalName: string;
  serviceId: string;
  serviceName: string;
  startTime: string;
  endTime: string;
  status: "CONFIRMED" | "COMPLETED" | "NO_SHOW" | "CANCELED";
  priceCents: number;
  durationMinutes: number;
  canCancel: boolean;
}

export interface BookingAdminResponse {
  id: string;
  organizationId: string;
  professionalId: string;
  professionalName: string;
  serviceId: string;
  serviceName: string;
  priceCents: number;
  durationMinutes: number;
  customerUserId: string;
  customerName: string;
  customerEmail: string;
  customerPhone?: string | null;
  startTime: string;
  endTime: string;
  status: "CONFIRMED" | "COMPLETED" | "NO_SHOW" | "CANCELED";
  canceledAt?: string | null;
  canceledByUserId?: string | null;
  pendingCompletion: boolean;
  createdAt: string;
}

export interface BookingFilters {
  professionalId?: string;
  status?: string;
  startDate?: string; // YYYY-MM-DD
  endDate?: string;   // YYYY-MM-DD
}

export async function createBooking(
  token: string,
  orgId: string,
  input: CreateBookingInput
): Promise<BookingResponse> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/bookings`, token, {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export async function getCustomerBookings(token: string): Promise<CustomerBookingResponse[]> {
  return fetchWithAuth("/api/v1/me/bookings", token, {
    method: "GET",
  });
}

export async function cancelCustomerBooking(token: string, bookingId: string): Promise<BookingResponse> {
  return fetchWithAuth(`/api/v1/me/bookings/${bookingId}/cancel`, token, {
    method: "POST",
  });
}

export async function getOrganizationBookings(
  token: string,
  orgId: string,
  filters: BookingFilters = {}
): Promise<BookingAdminResponse[]> {
  const params = new URLSearchParams();
  if (filters.professionalId) params.set("professionalId", filters.professionalId);
  if (filters.status) params.set("status", filters.status);
  if (filters.startDate) params.set("startDate", filters.startDate);
  if (filters.endDate) params.set("endDate", filters.endDate);

  const qs = params.toString();
  const endpoint = `/api/v1/organizations/${orgId}/bookings${qs ? `?${qs}` : ""}`;

  return fetchWithAuth(endpoint, token, {
    method: "GET",
  });
}

export async function updateBookingStatus(
  token: string,
  orgId: string,
  bookingId: string,
  status: "COMPLETED" | "NO_SHOW"
): Promise<BookingResponse> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/bookings/${bookingId}/status`, token, {
    method: "PATCH",
    body: JSON.stringify({ status }),
  });
}

export async function cancelStaffBooking(
  token: string,
  orgId: string,
  bookingId: string
): Promise<BookingResponse> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/bookings/${bookingId}/cancel`, token, {
    method: "POST",
  });
}
