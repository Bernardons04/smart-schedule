import { BookingAdminResponse } from "./api/bookings";
import { formatDateTimeSaoPaulo } from "./date";

/**
 * Strips all non-numeric characters from a phone string (e.g. "+55 (11) 99999-9999" -> "5511999999999").
 */
export function sanitizePhoneForWhatsApp(phone: string): string {
  return phone.replace(/\D/g, "");
}

/**
 * Builds a contextual wa.me link with prefilled message.
 * Returns null if phone is empty or invalid.
 */
export function buildWhatsAppLink(booking: BookingAdminResponse): string | null {
  if (!booking.customerPhone || !booking.customerPhone.trim()) {
    return null;
  }

  const cleanPhone = sanitizePhoneForWhatsApp(booking.customerPhone);
  if (!cleanPhone) {
    return null;
  }

  const formattedDateTime = formatDateTimeSaoPaulo(booking.startTime);
  const message = `Olá, ${booking.customerName}! Gostaria de falar sobre seu agendamento de ${booking.serviceName} marcado para ${formattedDateTime}.`;

  return `https://wa.me/${cleanPhone}?text=${encodeURIComponent(message)}`;
}

export interface BookingActionAvailability {
  canComplete: boolean;
  canNoShow: boolean;
  canCancel: boolean;
  hasPermission: boolean;
  completeDisabledReason?: string;
  noShowDisabledReason?: string;
  cancelDisabledReason?: string;
}

/**
 * Evaluates operational action availability based on booking status, temporal rules,
 * and user role permissions.
 *
 * Rules:
 * - Complete: status == CONFIRMED && now >= endTime && hasPermission
 * - NoShow: status == CONFIRMED && now >= startTime && hasPermission
 * - Cancel: status == CONFIRMED && hasPermission
 *
 * Permission:
 * - OWNER can act on any booking in the organization.
 * - COLLABORATOR can act only on bookings assigned to their own professional profile.
 */
export function evaluateBookingActions(
  booking: BookingAdminResponse,
  isOwner: boolean,
  currentUserProfId?: string,
  now: Date = new Date()
): BookingActionAvailability {
  const hasPermission = isOwner || (Boolean(currentUserProfId) && booking.professionalId === currentUserProfId);

  if (booking.status !== "CONFIRMED") {
    return {
      canComplete: false,
      canNoShow: false,
      canCancel: false,
      hasPermission,
      completeDisabledReason: "O agendamento não está confirmado.",
      noShowDisabledReason: "O agendamento não está confirmado.",
      cancelDisabledReason: "O agendamento não está confirmado.",
    };
  }

  if (!hasPermission) {
    return {
      canComplete: false,
      canNoShow: false,
      canCancel: false,
      hasPermission: false,
      completeDisabledReason: "Você não tem permissão para alterar agendamentos de outro profissional.",
      noShowDisabledReason: "Você não tem permissão para alterar agendamentos de outro profissional.",
      cancelDisabledReason: "Você não tem permissão para cancelar agendamentos de outro profissional.",
    };
  }

  const startTimeDate = new Date(booking.startTime);
  const endTimeDate = new Date(booking.endTime);

  const canComplete = now >= endTimeDate;
  const canNoShow = now >= startTimeDate;

  return {
    canComplete,
    canNoShow,
    canCancel: true,
    hasPermission: true,
    completeDisabledReason: !canComplete ? "Apenas após o término do atendimento." : undefined,
    noShowDisabledReason: !canNoShow ? "Apenas após o início do atendimento." : undefined,
  };
}
