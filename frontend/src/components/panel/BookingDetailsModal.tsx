"use client";

import { useEffect, useState } from "react";
import { BookingAdminResponse } from "@/lib/api/bookings";
import { formatDateTimeSaoPaulo } from "@/lib/date";
import { buildWhatsAppLink, evaluateBookingActions } from "@/lib/bookingModalActions";

export interface BookingDetailsModalProps {
  booking: BookingAdminResponse | null;
  isOpen: boolean;
  onClose: () => void;
  isOwner: boolean;
  currentUserProfId?: string;
  onUpdateStatus: (bookingId: string, status: "COMPLETED" | "NO_SHOW") => Promise<void>;
  onCancelBooking: (bookingId: string) => Promise<void>;
  actionLoadingId: string | null;
}

export function BookingDetailsModal({
  booking,
  isOpen,
  onClose,
  isOwner,
  currentUserProfId,
  onUpdateStatus,
  onCancelBooking,
  actionLoadingId,
}: BookingDetailsModalProps) {
  // Local clock updated every 30 s so action buttons appear as soon as
  // startTime / endTime is reached, without requiring modal close+reopen.
  const [now, setNow] = useState(() => new Date());
  useEffect(() => {
    if (!isOpen) return;
    const id = setInterval(() => setNow(new Date()), 30_000);
    return () => clearInterval(id);
  }, [isOpen]);

  if (!isOpen || !booking) return null;

  function formatMoney(cents: number) {
    return new Intl.NumberFormat("pt-BR", {
      style: "currency",
      currency: "BRL",
    }).format(cents / 100);
  }

  function getStatusBadge(status: BookingAdminResponse["status"]) {
    switch (status) {
      case "CONFIRMED":
        return <span className="px-2.5 py-0.5 rounded text-xs font-medium bg-emerald-500/20 text-[var(--ok)] border border-emerald-500/30">Confirmado</span>;
      case "COMPLETED":
        return <span className="px-2.5 py-0.5 rounded text-xs font-medium bg-blue-500/20 text-blue-400 border border-blue-500/30">Concluído</span>;
      case "NO_SHOW":
        return <span className="px-2.5 py-0.5 rounded text-xs font-medium bg-amber-500/20 text-amber-400 border border-amber-500/30">Não Compareceu</span>;
      case "CANCELED":
        return <span className="px-2.5 py-0.5 rounded text-xs font-medium bg-zinc-700/40 text-[var(--muted)] border border-[var(--line)]">Cancelado</span>;
    }
  }

  const actions = evaluateBookingActions(booking, isOwner, currentUserProfId, now);
  const waLink = buildWhatsAppLink(booking);
  const isLoading = actionLoadingId === booking.id;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/40 backdrop-blur-xs">
      <div className="bg-[var(--surface)] border border-[var(--line)] rounded-[10px] w-full max-w-lg shadow-2xl overflow-hidden animate-in fade-in zoom-in-95 duration-150">
        {/* Header */}
        <div className="px-6 py-4 border-b border-[var(--line)] flex items-center justify-between">
          <div>
            <h2 className="text-base font-bold text-[var(--ink)]">Detalhes do Agendamento</h2>
            <p className="text-xs text-[var(--muted)] mt-0.5">
              Profissional: <span className="text-[var(--ink)] font-medium">{booking.professionalName}</span>
            </p>
          </div>
          <button
            onClick={onClose}
            className="w-8 h-8 rounded-lg flex items-center justify-center text-[var(--muted)] hover:text-[var(--ink)] hover:bg-[var(--brand-soft)] transition text-lg"
            aria-label="Fechar"
          >
            ✕
          </button>
        </div>

        {/* Content Body */}
        <div className="p-6 space-y-5 text-xs text-[var(--ink)]">
          {/* Status & Pending Alert */}
          <div className="flex items-center justify-between bg-white/80 p-3 rounded-[10px] border border-[var(--line)]">
            <div>
              <span className="text-[var(--muted)] uppercase tracking-wider text-[10px] block font-semibold">Status</span>
              <div className="mt-1">{getStatusBadge(booking.status)}</div>
            </div>
            {booking.pendingCompletion && (
              <span
                title="Horário já encerrado mas ainda não concluído ou marcado como não comparecimento"
                className="px-2.5 py-1 rounded text-xs font-medium bg-amber-500/20 text-amber-300 border border-amber-500/40"
              >
                ⚠️ Pendente de finalização
              </span>
            )}
          </div>

          {/* Schedule Info */}
          <div className="grid grid-cols-2 gap-3 bg-[var(--bg)] p-3.5 rounded-[10px] border border-[var(--line)]">
            <div>
              <span className="text-[var(--muted)] uppercase tracking-wider text-[10px] block font-semibold">Início (Brasília)</span>
              <span className="text-[var(--ink)] font-medium text-xs mt-0.5 block">
                {formatDateTimeSaoPaulo(booking.startTime)}
              </span>
            </div>
            <div>
              <span className="text-[var(--muted)] uppercase tracking-wider text-[10px] block font-semibold">Término (Brasília)</span>
              <span className="text-[var(--ink)] font-medium text-xs mt-0.5 block">
                {formatDateTimeSaoPaulo(booking.endTime)}
              </span>
            </div>
          </div>

          {/* Service & Price */}
          <div className="grid grid-cols-2 gap-3 bg-[var(--bg)] p-3.5 rounded-[10px] border border-[var(--line)]">
            <div>
              <span className="text-[var(--muted)] uppercase tracking-wider text-[10px] block font-semibold">Serviço</span>
              <span className="text-[var(--ink)] font-medium text-xs mt-0.5 block">{booking.serviceName}</span>
              <span className="text-[var(--muted)] text-[11px] block mt-0.5">{booking.durationMinutes} minutos</span>
            </div>
            <div>
              <span className="text-[var(--muted)] uppercase tracking-wider text-[10px] block font-semibold">Valor Cobrado</span>
              <span className="text-[var(--ok)] font-bold text-sm mt-0.5 block">
                {formatMoney(booking.priceCents)}
              </span>
            </div>
          </div>

          {/* Customer Details & WhatsApp */}
          <div className="p-3.5 rounded-[10px] bg-[var(--bg)] border border-[var(--line)] space-y-2.5">
            <span className="text-[var(--muted)] uppercase tracking-wider text-[10px] block font-semibold">Dados do Cliente</span>
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <div>
                <span className="text-[var(--ink)] font-medium block text-xs">{booking.customerName}</span>
                <span className="text-[var(--muted)] text-xs block">{booking.customerEmail}</span>
                {booking.customerPhone && (
                  <span className="text-[var(--ok)] text-xs font-medium block mt-0.5">{booking.customerPhone}</span>
                )}
              </div>

              {/* WhatsApp Action Button */}
              {waLink && (
                <a
                  href={waLink}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[var(--accent)] hover:brightness-95 text-[#2B0F07] text-[var(--ink)] font-medium text-xs transition shadow-sm self-start sm:self-center"
                >
                  <span>💬 Conversar no WhatsApp</span>
                </a>
              )}
            </div>
          </div>
        </div>

        {/* Operational Actions Footer */}
        <div className="px-6 py-4 bg-[var(--bg)] border-t border-[var(--line)] flex items-center justify-between gap-2">
          <button
            onClick={onClose}
            className="px-4 py-2 rounded-lg border border-[var(--line)] bg-[var(--surface)] hover:bg-[var(--bg)] text-[var(--ink)] text-xs font-medium transition"
          >
            Fechar
          </button>

          {booking.status === "CONFIRMED" ? (
            <div className="flex items-center gap-2">
              <button
                onClick={() => onUpdateStatus(booking.id, "COMPLETED")}
                disabled={isLoading || !actions.canComplete}
                title={actions.completeDisabledReason || "Concluir agendamento"}
                className="px-3 py-1.5 rounded-lg bg-blue-600 hover:bg-blue-500 text-white text-xs font-medium transition disabled:opacity-40 disabled:cursor-not-allowed"
              >
                {isLoading && actionLoadingId === booking.id ? "Processando..." : "Concluir"}
              </button>
              <button
                onClick={() => onUpdateStatus(booking.id, "NO_SHOW")}
                disabled={isLoading || !actions.canNoShow}
                title={actions.noShowDisabledReason || "Marcar cliente como não compareceu"}
                className="px-3 py-1.5 rounded-lg border border-amber-500/40 bg-amber-500/10 hover:bg-amber-500/20 text-amber-300 text-xs font-medium transition disabled:opacity-40 disabled:cursor-not-allowed"
              >
                {isLoading && actionLoadingId === booking.id ? "Processando..." : "Não Compareceu"}
              </button>
              <button
                onClick={() => onCancelBooking(booking.id)}
                disabled={isLoading || !actions.canCancel}
                title={actions.cancelDisabledReason || "Cancelar agendamento"}
                className="px-3 py-1.5 rounded-lg border border-rose-500/30 bg-rose-500/10 hover:bg-rose-500/20 text-rose-400 text-xs font-medium transition disabled:opacity-40 disabled:cursor-not-allowed"
              >
                {isLoading && actionLoadingId === booking.id ? "Processando..." : "Cancelar"}
              </button>
            </div>
          ) : (
            <span className="text-xs text-[var(--muted)]">Este agendamento já está em estado terminal.</span>
          )}
        </div>
      </div>
    </div>
  );
}

