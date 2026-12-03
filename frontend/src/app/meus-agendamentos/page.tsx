"use client";

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import Link from "next/link";
import Swal from "sweetalert2";
import { createClient } from "@/lib/supabase/client";
import { getCustomerBookings, cancelCustomerBooking, CustomerBookingResponse } from "@/lib/api/bookings";
import { isApiError } from "@/lib/api/errors";
import { formatDateTimeSaoPaulo } from "@/lib/date";

export default function MyBookingsPage() {
  const router = useRouter();
  const [token, setToken] = useState<string | null>(null);
  const [bookings, setBookings] = useState<CustomerBookingResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [cancelingId, setCancelingId] = useState<string | null>(null);

  function formatMoney(cents: number) {
    return new Intl.NumberFormat("pt-BR", {
      style: "currency",
      currency: "BRL",
    }).format(cents / 100);
  }

  async function loadBookings(authToken: string) {
    setLoading(true);
    try {
      const data = await getCustomerBookings(authToken);
      setBookings(data || []);
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro",
        text: err.message || "Erro ao carregar seus agendamentos.",
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#3b82f6",
      });
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    async function init() {
      const supabase = createClient();
      const {
        data: { session },
      } = await supabase.auth.getSession();

      if (!session?.access_token) {
        router.push("/login?next=/meus-agendamentos");
        return;
      }

      setToken(session.access_token);
      loadBookings(session.access_token);
    }

    init();
  }, [router]);

  async function handleCancel(booking: CustomerBookingResponse) {
    if (!token) return;

    const result = await Swal.fire({
      title: "Cancelar Agendamento?",
      text: `Deseja realmente cancelar seu agendamento de ${booking.serviceName} com ${booking.professionalName}?`,
      icon: "warning",
      showCancelButton: true,
      confirmButtonText: "Sim, Cancelar",
      cancelButtonText: "Voltar",
      background: "#18181b",
      color: "#fff",
      confirmButtonColor: "#ef4444",
      cancelButtonColor: "#3f3f46",
    });

    if (result.isConfirmed) {
      try {
        setCancelingId(booking.id);
        await cancelCustomerBooking(token, booking.id);
        Swal.fire({
          icon: "success",
          title: "Agendamento Cancelado",
          text: "Seu agendamento foi cancelado com sucesso.",
          background: "#18181b",
          color: "#fff",
          confirmButtonColor: "#10b981",
        });
        loadBookings(token);
      } catch (err: unknown) {
        if (isApiError(err) && err.status === 401) {
          Swal.fire({
            icon: "warning",
            title: "Sessão Expirada",
            text: "Sua sessão expirou. Faça login novamente.",
            background: "#18181b",
            color: "#fff",
            confirmButtonColor: "#3b82f6",
          }).then(() => router.push("/login?next=/meus-agendamentos"));
        } else if (isApiError(err) && err.status === 422) {
          Swal.fire({
            icon: "error",
            title: "Cancelamento Não Permitido",
            text: err.detail || err.title || "O prazo de cancelamento para este agendamento já expirou.",
            background: "#18181b",
            color: "#fff",
            confirmButtonColor: "#ef4444",
          });
        } else {
          const message = isApiError(err) ? (err.detail || err.title || err.message) : (err instanceof Error ? err.message : "Erro ao cancelar agendamento.");
          Swal.fire({
            icon: "error",
            title: "Não foi possível cancelar",
            text: message,
            background: "#18181b",
            color: "#fff",
            confirmButtonColor: "#ef4444",
          });
        }
      } finally {
        setCancelingId(null);
      }
    }
  }

  const upcomingBookings = bookings.filter((b) => b.status === "CONFIRMED");
  const pastBookings = bookings.filter((b) => b.status !== "CONFIRMED");

  function getStatusBadge(status: CustomerBookingResponse["status"]) {
    switch (status) {
      case "CONFIRMED":
        return <span className="px-2 py-0.5 rounded text-xs font-medium bg-emerald-500/20 text-emerald-400 border border-emerald-500/30">Confirmado</span>;
      case "COMPLETED":
        return <span className="px-2 py-0.5 rounded text-xs font-medium bg-blue-500/20 text-blue-400 border border-blue-500/30">Concluído</span>;
      case "NO_SHOW":
        return <span className="px-2 py-0.5 rounded text-xs font-medium bg-amber-500/20 text-amber-400 border border-amber-500/30">Não Compareceu</span>;
      case "CANCELED":
        return <span className="px-2 py-0.5 rounded text-xs font-medium bg-zinc-700/40 text-zinc-400 border border-zinc-700/50">Cancelado</span>;
    }
  }

  return (
    <div className="min-h-screen bg-zinc-950 text-zinc-100 flex flex-col">
      <header className="border-b border-zinc-800 bg-zinc-900/60 p-4">
        <div className="max-w-4xl mx-auto flex items-center justify-between">
          <Link href="/panel" className="text-sm font-semibold text-white flex items-center gap-2">
            <span>← Painel</span>
          </Link>
          <h1 className="text-lg font-bold text-white">Meus Agendamentos</h1>
          <div className="w-16"></div>
        </div>
      </header>

      <main className="max-w-4xl mx-auto w-full px-4 py-8 flex-1 space-y-8">
        {loading ? (
          <div className="text-center py-12 text-zinc-500 text-sm">Carregando seus agendamentos...</div>
        ) : (
          <>
            {/* Upcoming Section */}
            <section className="space-y-4">
              <h2 className="text-base font-semibold text-white">Próximos Agendamentos</h2>
              {upcomingBookings.length === 0 ? (
                <div className="p-6 rounded-xl border border-zinc-800 bg-zinc-900/40 text-center text-sm text-zinc-500">
                  Você não possui nenhum agendamento futuro confirmado.
                </div>
              ) : (
                <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                  {upcomingBookings.map((b) => (
                    <div
                      key={b.id}
                      className="p-5 rounded-2xl border border-zinc-800 bg-zinc-900/70 space-y-4 flex flex-col justify-between"
                    >
                      <div className="space-y-2">
                        <div className="flex items-start justify-between gap-2">
                          <div>
                            <Link
                              href={`/schedule/${b.organizationSlug}`}
                              className="text-xs font-semibold text-blue-400 hover:underline block"
                            >
                              {b.organizationName}
                            </Link>
                            <h3 className="text-base font-bold text-white mt-0.5">{b.serviceName}</h3>
                          </div>
                          {getStatusBadge(b.status)}
                        </div>

                        <div className="text-xs text-zinc-400 space-y-1 pt-1">
                          <div>Profissional: <span className="text-zinc-200 font-medium">{b.professionalName}</span></div>
                          <div>Data: <span className="text-zinc-200 font-medium">{formatDateTimeSaoPaulo(b.startTime)}</span></div>
                          <div>Duração: <span className="text-zinc-200 font-medium">{b.durationMinutes} min</span></div>
                          <div>Valor: <span className="text-emerald-400 font-medium">{formatMoney(b.priceCents)}</span></div>
                        </div>
                      </div>

                      <div className="pt-3 border-t border-zinc-800/80 flex items-center justify-between gap-2">
                        {b.canCancel ? (
                          <button
                            onClick={() => handleCancel(b)}
                            disabled={cancelingId === b.id}
                            className="px-3 py-1.5 rounded-lg border border-rose-500/30 bg-rose-500/10 hover:bg-rose-500/20 text-rose-400 text-xs font-medium transition disabled:opacity-50"
                          >
                            {cancelingId === b.id ? "Cancelando..." : "Cancelar Agendamento"}
                          </button>
                        ) : (
                          <span
                            title="O prazo mínimo de cancelamento deste agendamento já expirou."
                            className="text-[11px] text-zinc-500 cursor-not-allowed"
                          >
                            Cancelamento indisponível (prazo limite atingido)
                          </span>
                        )}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </section>

            {/* History Section */}
            <section className="space-y-4 pt-6 border-t border-zinc-800/80">
              <h2 className="text-base font-semibold text-zinc-400">Histórico de Agendamentos</h2>
              {pastBookings.length === 0 ? (
                <div className="p-6 rounded-xl border border-zinc-800 bg-zinc-900/40 text-center text-sm text-zinc-500">
                  Nenhum agendamento anterior no histórico.
                </div>
              ) : (
                <div className="divide-y divide-zinc-800/80 border border-zinc-800 rounded-xl bg-zinc-900/40 overflow-hidden">
                  {pastBookings.map((b) => (
                    <div key={b.id} className="p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3 text-sm">
                      <div className="space-y-0.5">
                        <div className="flex items-center gap-2">
                          <span className="font-semibold text-white">{b.serviceName}</span>
                          <span className="text-xs text-zinc-500">• {b.organizationName}</span>
                        </div>
                        <div className="text-xs text-zinc-400">
                          Com {b.professionalName} em {formatDateTimeSaoPaulo(b.startTime)}
                        </div>
                      </div>
                      <div className="flex items-center gap-3">
                        <span className="text-xs text-zinc-300 font-medium">{formatMoney(b.priceCents)}</span>
                        {getStatusBadge(b.status)}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </section>
          </>
        )}
      </main>
    </div>
  );
}
