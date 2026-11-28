import { ApiError, ProblemDetail } from "./errors";

export interface PublicService {
  id: string;
  name: string;
  description?: string | null;
  imageUrl?: string | null;
  priceCents: number;
  currency: string;
  durationMinutes: number;
}

export interface PublicProfessional {
  id: string;
  name: string;
  bio?: string | null;
  avatarUrl?: string | null;
  serviceIds: string[];
}

export interface PublicOrganizationResponse {
  id: string;
  name: string;
  slug: string;
  logoUrl?: string | null;
  coverUrl?: string | null;
  addressText?: string | null;
  contactPhone?: string | null;
  cancellationNoticeHours: number;
  primaryColor?: string;
  themeMode?: "light" | "dark";
  services: PublicService[];
  professionals: PublicProfessional[];
}

export interface AvailableSlotDto {
  startTime: string; // ISO OffsetDateTime
  endTime: string;   // ISO OffsetDateTime
  available?: boolean; // Optional; all slots returned by the availability endpoint represent available slots unless explicitly false
}

export interface AvailabilityResponse {
  date: string; // YYYY-MM-DD
  slots: AvailableSlotDto[];
}

const API_BASE_URL = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080";

export async function getPublicOrganization(slug: string): Promise<PublicOrganizationResponse> {
  const res = await fetch(`${API_BASE_URL}/api/v1/public/organizations/${slug}`, {
    headers: {
      "Content-Type": "application/json",
    },
    cache: "no-store",
  });

  if (!res.ok) {
    let problem: ProblemDetail | null = null;
    try {
      problem = await res.json();
    } catch {
      // ignore
    }
    throw new ApiError(res.status, problem, "Organização não encontrada");
  }

  return res.json();
}

export async function getAvailability(
  orgId: string,
  professionalId: string,
  serviceId: string,
  date: string
): Promise<AvailabilityResponse> {
  const params = new URLSearchParams({
    professionalId,
    serviceId,
    date,
  });

  const res = await fetch(`${API_BASE_URL}/api/v1/organizations/${orgId}/availability?${params.toString()}`, {
    headers: {
      "Content-Type": "application/json",
    },
    cache: "no-store",
  });

  if (!res.ok) {
    let problem: ProblemDetail | null = null;
    try {
      problem = await res.json();
    } catch {
      // ignore
    }
    throw new ApiError(res.status, problem, "Erro ao buscar disponibilidade");
  }

  return res.json();
}
