import { fetchWithAuth } from "./organizations";

/** Reflects ServiceResponse from the backend exactly (price stored in cents). */
export interface Service {
  id: string;
  organizationId: string;
  name: string;
  description?: string | null;
  /** Price in cents (integer). Divide by 100 to display in BRL. */
  priceCents: number;
  currency: string;
  durationMinutes: number;
  imageUrl?: string | null;
  isActive: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateServiceInput {
  name: string;
  description?: string;
  /** Price in cents (integer). Multiply user input (reals) by 100 before sending. */
  priceCents: number;
  currency?: string;
  durationMinutes: number;
}

export interface UpdateServiceInput {
  name: string;
  description?: string;
  /** Price in cents (integer). Multiply user input (reals) by 100 before sending. */
  priceCents: number;
  currency?: string;
  durationMinutes: number;
}

/** Format cents (integer) to a BRL display string, e.g. 5000 → "R$ 50,00" */
export function formatPriceBRL(priceCents: number): string {
  return new Intl.NumberFormat("pt-BR", {
    style: "currency",
    currency: "BRL",
  }).format(priceCents / 100);
}

/** Convert a BRL real value string (e.g. "50.00" or "50,00") to integer cents. */
export function realsToCents(value: string): number {
  const normalized = value.replace(",", ".");
  return Math.round(parseFloat(normalized) * 100);
}

/** Convert integer cents to a decimal string for <input type="number"> display (e.g. 5000 → "50.00") */
export function centsToRealsString(priceCents: number): string {
  return (priceCents / 100).toFixed(2);
}

export async function listServices(
  orgId: string,
  token: string,
  activeOnly?: boolean
): Promise<Service[]> {
  const query = activeOnly ? "?activeOnly=true" : "";
  return fetchWithAuth(`/api/v1/organizations/${orgId}/services${query}`, token);
}

export async function getService(
  orgId: string,
  serviceId: string,
  token: string
): Promise<Service> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/services/${serviceId}`, token);
}

export async function createService(
  orgId: string,
  input: CreateServiceInput,
  token: string
): Promise<Service> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/services`, token, {
    method: "POST",
    body: JSON.stringify({
      currency: "BRL",
      ...input,
    }),
  });
}

export async function updateService(
  orgId: string,
  serviceId: string,
  input: UpdateServiceInput,
  token: string
): Promise<Service> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/services/${serviceId}`, token, {
    method: "PUT",
    body: JSON.stringify({
      currency: "BRL",
      ...input,
    }),
  });
}

export async function updateServiceStatus(
  orgId: string,
  serviceId: string,
  isActive: boolean,
  token: string
): Promise<Service> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/services/${serviceId}/status`, token, {
    method: "PATCH",
    body: JSON.stringify({ isActive }),
  });
}

export async function deactivateService(
  orgId: string,
  serviceId: string,
  token: string
): Promise<void> {
  return fetchWithAuth(`/api/v1/organizations/${orgId}/services/${serviceId}`, token, {
    method: "DELETE",
  });
}

export async function uploadServiceImage(
  orgId: string,
  serviceId: string,
  file: File,
  token: string
): Promise<Service> {
  const baseUrl = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080";
  const formData = new FormData();
  formData.append("file", file);

  const res = await fetch(`${baseUrl}/api/v1/organizations/${orgId}/services/${serviceId}/image`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${token}`,
    },
    body: formData,
  });

  if (!res.ok) {
    let errorDetail = "Falha no upload da imagem";
    try {
      const problem = await res.json();
      errorDetail = problem.detail || problem.title || errorDetail;
    } catch {
      // fallback
    }
    throw new Error(errorDetail);
  }

  return res.json();
}
