import { fetchWithAuth } from "./organizations";

export interface Professional {
  id: string;
  organizationId: string;
  /** References public.users.id — NOT auth.users.id. Compare with UserProfile.id. */
  userId: string;
  name: string;
  email: string;
  avatarUrl?: string | null;
  bio?: string | null;
  isActive: boolean;
  serviceIds: string[];
  createdAt: string;
  updatedAt: string;
}

export interface UpdateProfessionalInput {
  bio?: string;
  isActive?: boolean;
}

export interface WorkingHourInterval {
  dayOfWeek: number; // 1 = Monday, 7 = Sunday
  startTime: string; // HH:mm
  endTime: string; // HH:mm
}

export interface WorkingHourResponse {
  professionalId: string;
  intervals: WorkingHourInterval[];
}

/**
 * The internal user profile from public.users.
 * UserProfile.id == Professional.userId (same domain).
 * This is NOT the same as session.user.id which comes from auth.users.
 */
export interface UserProfile {
  id: string;
  authId: string;
  email: string;
  name: string;
  avatarUrl?: string | null;
  phone?: string | null;
  createdAt: string;
  updatedAt: string;
}

/**
 * Fetches the authenticated user's internal profile from public.users.
 * Use UserProfile.id to compare with Professional.userId — not session.user.id.
 */
export async function getCurrentUser(token: string): Promise<UserProfile> {
  return fetchWithAuth("/api/v1/users/me", token);
}

export async function listProfessionals(
  orgId: string,
  token: string
): Promise<Professional[]> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/professionals`, token);
}

export async function getProfessional(
  orgId: string,
  professionalId: string,
  token: string
): Promise<Professional> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/professionals/${professionalId}`, token);
}

export async function updateProfessional(
  orgId: string,
  professionalId: string,
  input: UpdateProfessionalInput,
  token: string
): Promise<Professional> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/professionals/${professionalId}`, token, {
    method: "PATCH",
    body: JSON.stringify(input),
  });
}

export async function syncProfessionalServices(
  orgId: string,
  professionalId: string,
  serviceIds: string[],
  token: string
): Promise<Professional> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/professionals/${professionalId}/services`, token, {
    method: "PUT",
    body: JSON.stringify({ serviceIds }),
  });
}

export async function getWorkingHours(
  orgId: string,
  professionalId: string,
  token: string
): Promise<WorkingHourResponse> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/professionals/${professionalId}/working-hours`, token);
}

export async function updateWorkingHours(
  orgId: string,
  professionalId: string,
  intervals: WorkingHourInterval[],
  token: string
): Promise<WorkingHourResponse> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/professionals/${professionalId}/working-hours`, token, {
    method: "PUT",
    body: JSON.stringify({ intervals }),
  });
}
