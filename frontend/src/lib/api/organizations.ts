import { ApiError, ProblemDetail } from "./errors";

export { ApiError, isApiError } from "./errors";
export type { ProblemDetail } from "./errors";

export interface Organization {
  id: string;
  name: string;
  slug: string;
  logoUrl?: string | null;
  coverUrl?: string | null;
  addressText?: string | null;
  contactPhone?: string | null;
  cancellationNoticeHours: number;
  role: "OWNER" | "COLLABORATOR";
  createdAt: string;
  updatedAt: string;
}

export interface Member {
  organizationId: string;
  userId: string;
  email: string;
  name: string;
  avatarUrl?: string | null;
  role: "OWNER" | "COLLABORATOR";
  isActive: boolean;
  createdAt: string;
}

export interface CreateOrganizationInput {
  name: string;
  logoUrl?: string;
  coverUrl?: string;
  addressText?: string;
  contactPhone?: string;
  cancellationNoticeHours?: number;
}

export async function fetchWithAuth(endpoint: string, token: string, options: RequestInit = {}) {
  const baseUrl = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080";
  const res = await fetch(`${baseUrl}${endpoint}`, {
    ...options,
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${token}`,
      ...options.headers,
    },
  });

  if (!res.ok) {
    let problem: ProblemDetail | null = null;
    try {
      problem = await res.json();
    } catch {
      // ignore non-json error responses
    }
    throw new ApiError(res.status, problem, "Request failed");
  }

  if (res.status === 204) {
    return null;
  }

  return res.json();
}

export async function getOrganizations(token: string): Promise<Organization[]> {
  return fetchWithAuth("/api/v1/organizations", token);
}

export async function getOrganization(token: string, orgId: string): Promise<Organization> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}`, token);
}

export async function createOrganization(token: string, data: CreateOrganizationInput): Promise<Organization> {
  return fetchWithAuth("/api/v1/organizations", token, {
    method: "POST",
    body: JSON.stringify(data),
  });
}

export async function getOrganizationMembers(token: string, orgId: string): Promise<Member[]> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/members`, token);
}

export async function inviteMember(token: string, orgId: string, email: string): Promise<Member> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/members`, token, {
    method: "POST",
    body: JSON.stringify({ email }),
  });
}

export async function deactivateMember(token: string, orgId: string, userId: string): Promise<void> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/members/${userId}`, token, {
    method: "DELETE",
  });
}
