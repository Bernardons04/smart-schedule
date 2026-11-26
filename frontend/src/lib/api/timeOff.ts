import { fetchWithAuth } from "./organizations";

export interface CreateTimeOffInput {
  startDateTime: string; // ISO Instant
  endDateTime: string;   // ISO Instant
  reason?: string;
}

export interface TimeOffResponse {
  id: string;
  professionalId: string;
  startDateTime: string;
  endDateTime: string;
  reason?: string | null;
  createdAt: string;
}

export async function listTimeOffs(
  token: string,
  orgId: string,
  profId: string
): Promise<TimeOffResponse[]> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/professionals/${profId}/time-off`, token, {
    method: "GET",
  });
}

export async function createTimeOff(
  token: string,
  orgId: string,
  profId: string,
  input: CreateTimeOffInput
): Promise<TimeOffResponse> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/professionals/${profId}/time-off`, token, {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export async function deleteTimeOff(
  token: string,
  orgId: string,
  profId: string,
  timeOffId: string
): Promise<void> {
  await fetchWithAuth(`/api/v1/organizations/${orgId}/professionals/${profId}/time-off/${timeOffId}`, token, {
    method: "DELETE",
  });
}
