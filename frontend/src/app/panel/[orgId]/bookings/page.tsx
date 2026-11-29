"use client";

import { useEffect, useState, useRef, useCallback } from "react";
import { useParams, useRouter } from "next/navigation";
import dynamic from "next/dynamic";
import Swal from "sweetalert2";
import { createClient } from "@/lib/supabase/client";
import {
  getOrganizationBookings,
  updateBookingStatus,
  cancelStaffBooking,
  BookingAdminResponse,
  BookingFilters,
} from "@/lib/api/bookings";
import { isApiError } from "@/lib/api/errors";
import { getOrganization } from "@/lib/api/organizations";
import { listProfessionals, Professional, getCurrentUser } from "@/lib/api/professionals";
import { formatDateTimeSaoPaulo } from "@/lib/date";
import { evaluateBookingActions } from "@/lib/bookingModalActions";
import { loadCalendarEvents } from "@/lib/calendarDataLoader";
import { BookingDetailsModal } from "@/components/panel/BookingDetailsModal";
import type { EventInput, DatesSetArg, EventClickArg } from "@fullcalendar/core";
import { Calendar as CalendarIcon, Table as TableIcon } from "lucide-react";

// Dynamically import FullCalendar wrapper without SSR to prevent hydration issues
const BookingCalendarView = dynamic(
  () => import("@/components/panel/BookingCalendarView").then((mod) => mod.BookingCalendarView),
  {
    ssr: false,
    loading: () => (
      <div className="border border-[var(--line)] rounded-[10px] p-12 bg-[var(--surface)] text-center text-xs text-[var(--muted)]">
        Carregando calendário...
      </div>
    ),
  }
);

export default function OrganizationBookingsPage() {
  const params = useParams();
  const router = useRouter();
  const orgId = params.orgId as string;

  const [token, setToken] = useState<string | null>(null);
  const [isOwner, setIsOwner] = useState(false);
  const [currentUserProfId, setCurrentUserProfId] = useState<string | undefined>(undefined);
  const [professionals, setProfessionals] = useState<Professional[]>([]);
  const [bookings, setBookings] = useState<BookingAdminResponse[]>([]);
  const [loading, setLoading] = useState(true);

  // View Mode: "calendar" (default) or "table"
  const [viewMode, setViewMode] = useState<"calendar" | "table">("calendar");

  // Calendar states
  const [calendarEvents, setCalendarEvents] = useState<EventInput[]>([]);
  const [calendarLoading, setCalendarLoading] = useState(false);
  const [selectedBookingForModal, setSelectedBookingForModal] = useState<BookingAdminResponse | null>(null);
  const [modalOpen, setModalOpen] = useState(false);
  const requestIdRef = useRef(0);
  const currentRangeRef = useRef<{ startStr: string; endStr: string } | null>(null);

  // Filters
  const [filterProf, setFilterProf] = useState<string>("");
  const [filterStatus, setFilterStatus] = useState<string>("");
  const [filterStartDate, setFilterStartDate] = useState<string>("");
  const [filterEndDate, setFilterEndDate] = useState<string>("");

  const [actionLoadingId, setActionLoadingId] = useState<string | null>(null);

  function formatMoney(cents: number) {
    return new Intl.NumberFormat("pt-BR", {
      style: "currency",
      currency: "BRL",
    }).format(cents / 100);
  }

  async function fetchBookings(authToken: string, filters: BookingFilters) {
    setLoading(true);
    try {
      const data = await getOrganizationBookings(authToken, orgId, filters);
      setBookings(data || []);
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro",
        text: err.message || "Erro ao carregar agendamentos da organização.",
        background: "#FFFFFF",
        color: "#182A2B",
        confirmButtonColor: "#0F5257",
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

      if (!session?.access_token) return;

      setToken(session.access_token);

      try {
        const [orgData, profsData, userProfile] = await Promise.all([
          getOrganization(session.access_token, orgId),
          listProfessionals(orgId, session.access_token),
          getCurrentUser(session.access_token),
        ]);
        const owner = orgData.role === "OWNER";
        setIsOwner(owner);
        setProfessionals(profsData || []);

        // Find current user's professional profile if collaborator
        const userProf = (profsData || []).find((p) => p.userId === userProfile.id);
        if (userProf) {
          setCurrentUserProfId(userProf.id);
        }

        fetchBookings(session.access_token, {});

        // Se o FullCalendar já disparou datesSet antes do término do init, carrega a agenda agora com token e profs prontos
        if (currentRangeRef.current) {
          fetchCalendarData(
            currentRangeRef.current.startStr,
            currentRangeRef.current.endStr,
            undefined,
            session.access_token,
            owner,
            userProf?.id,
            profsData || []
          );
        }
      } catch (err: any) {
        Swal.fire({
          icon: "error",
          title: "Erro de permissão",
          text: err.message || "Erro ao carregar dados da organização.",
          background: "#FFFFFF",
          color: "#182A2B",
          confirmButtonColor: "#0F5257",
        });
      }
    }

    if (orgId) {
      init();
    }
  }, [orgId]);

  // Calendar data loader protected against race conditions
  const fetchCalendarData = useCallback(
    async (
      startStr: string,
      endStr: string,
      profId?: string,
      overrideToken?: string,
      overrideIsOwner?: boolean,
      overrideUserProfId?: string,
      overrideProfs?: Professional[],
      statusFilter?: string
    ) => {
      const activeToken = overrideToken || token;
      if (!activeToken) return;

      const currentReqId = ++requestIdRef.current;
      setCalendarLoading(true);

      try {
        const result = await loadCalendarEvents({
          token: activeToken,
          orgId,
          startStr,
          endStr,
          selectedProfId: profId !== undefined ? profId : filterProf,
          selectedStatus: statusFilter !== undefined ? statusFilter : filterStatus,
          isOwner: overrideIsOwner !== undefined ? overrideIsOwner : isOwner,
          currentUserProfId: overrideUserProfId !== undefined ? overrideUserProfId : currentUserProfId,
          professionals: overrideProfs || professionals,
        });

        // Ignore out-of-order responses from superseded windows
        if (currentReqId === requestIdRef.current) {
          setCalendarEvents(result.events);

          // Communicate partial time_off failures if any occurred during team query
          if (result.timeOffFailures.length > 0) {
            const failedNames = result.timeOffFailures.map((f) => f.professionalName).join(", ");
            Swal.fire({
              icon: "warning",
              title: "Atenção: Bloqueios Parciais",
              text: `Não foi possível carregar os bloqueios de: ${failedNames}. Os agendamentos confirmados continuam sendo exibidos.`,
              background: "#FFFFFF",
              color: "#182A2B",
              confirmButtonColor: "#0F5257",
            });
          }
        }
      } catch (err: any) {
        if (currentReqId === requestIdRef.current) {
          Swal.fire({
            icon: "error",
            title: "Erro ao Carregar Agenda",
            text: err.message || "Não foi possível carregar os agendamentos ou bloqueios do profissional.",
            background: "#FFFFFF",
            color: "#182A2B",
            confirmButtonColor: "#ef4444",
          });
        }
      } finally {
        if (currentReqId === requestIdRef.current) {
          setCalendarLoading(false);
        }
      }
    },
    [token, orgId, filterProf, isOwner, currentUserProfId, professionals]
  );

  const handleDatesSet = useCallback(
    (arg: DatesSetArg) => {
      // Se a janela mudou, atualiza a ref
      const isSameRange =
        currentRangeRef.current &&
        currentRangeRef.current.startStr === arg.startStr &&
        currentRangeRef.current.endStr === arg.endStr;

      currentRangeRef.current = { startStr: arg.startStr, endStr: arg.endStr };

      // Se for a mesma janela e os eventos já estão carregados (ou se não temos token ainda), evita requisição duplicada
      if (isSameRange && calendarEvents.length > 0) {
        return;
      }

      // Se ainda não temos token (montagem inicial), o init() chamará fetchCalendarData assim que terminar
      if (!token) {
        return;
      }

      fetchCalendarData(arg.startStr, arg.endStr);
    },
    [fetchCalendarData, token, calendarEvents.length]
  );

  const handleEventClick = useCallback((arg: EventClickArg) => {
    const ext = arg.event.extendedProps;
    if (ext && ext.type === "booking" && ext.booking) {
      setSelectedBookingForModal(ext.booking);
      setModalOpen(true);
    }
  }, []);

  function handleFilterProfChange(newProfId: string) {
    setFilterProf(newProfId);
    if (viewMode === "calendar" && currentRangeRef.current) {
      fetchCalendarData(currentRangeRef.current.startStr, currentRangeRef.current.endStr, newProfId);
    }
  }

  function handleFilterStatusChange(newStatus: string) {
    setFilterStatus(newStatus);
    if (viewMode === "calendar" && currentRangeRef.current) {
      fetchCalendarData(
        currentRangeRef.current.startStr,
        currentRangeRef.current.endStr,
        undefined,
        undefined,
        undefined,
        undefined,
        undefined,
        newStatus
      );
    }
  }

  function handleApplyFilters() {
    if (!token) return;
    const filters: BookingFilters = {};
    if (filterProf) filters.professionalId = filterProf;
    if (filterStatus) filters.status = filterStatus;
    if (filterStartDate) filters.startDate = filterStartDate;
    if (filterEndDate) filters.endDate = filterEndDate;
    fetchBookings(token, filters);
  }

  function handleClearFilters() {
    setFilterProf("");
    setFilterStatus("");
    setFilterStartDate("");
    setFilterEndDate("");
    if (token) {
      fetchBookings(token, {});
    }
  }

  async function handleUpdateStatus(bookingId: string, newStatus: "COMPLETED" | "NO_SHOW") {
    if (!token) return;

    const actionLabel = newStatus === "COMPLETED" ? "Concluir Agendamento" : "Marcar Não Comparecimento";
    const confirmText =
      newStatus === "COMPLETED"
        ? "Confirma que o serviço foi realizado com sucesso?"
        : "Confirma que o cliente não compareceu ao horário agendado?";

    const confirm = await Swal.fire({
      title: actionLabel,
      text: confirmText,
      icon: "question",
      showCancelButton: true,
      confirmButtonText: "Sim, Confirmar",
      cancelButtonText: "Cancelar",
      background: "#FFFFFF",
      color: "#182A2B",
      confirmButtonColor: newStatus === "COMPLETED" ? "#10b981" : "#f59e0b",
      cancelButtonColor: "#3f3f46",
    });

    if (confirm.isConfirmed) {
      try {
        setActionLoadingId(bookingId);
        await updateBookingStatus(token, orgId, bookingId, newStatus);
        Swal.fire({
          icon: "success",
          title: "Status Atualizado",
          text: "O status do agendamento foi atualizado com sucesso.",
          background: "#FFFFFF",
          color: "#182A2B",
          confirmButtonColor: "#10b981",
        });
        if (viewMode === "table") {
          // Atualização local de estado na visualização de tabela
          setBookings((prev) => {
            // Se o filtro de status estiver ativo e não corresponder ao novo status, remove da lista
            if (filterStatus && filterStatus !== newStatus) {
              return prev.filter((b) => b.id !== bookingId);
            }
            return prev.map((b) =>
              b.id === bookingId
                ? {
                    ...b,
                    status: newStatus,
                    pendingCompletion: false,
                  }
                : b
            );
          });
        } else {
          // Visualização de calendário mantém refetch
          handleApplyFilters();
          if (currentRangeRef.current) {
            fetchCalendarData(currentRangeRef.current.startStr, currentRangeRef.current.endStr);
          }
        }
        setModalOpen(false);
      } catch (err: unknown) {
        if (isApiError(err) && err.status === 401) {
          Swal.fire({
            icon: "warning",
            title: "Sessão Expirada",
            text: "Sua sessão expirou. Faça login novamente.",
            background: "#FFFFFF",
            color: "#182A2B",
            confirmButtonColor: "#0F5257",
          }).then(() => router.push(`/login?next=/panel/${orgId}/bookings`));
        } else if (isApiError(err) && err.status === 422) {
          Swal.fire({
            icon: "error",
            title: "Transição Não Permitida",
            text: err.detail || err.title || "A operação não respeita as regras temporais ou o ciclo de vida do agendamento.",
            background: "#FFFFFF",
            color: "#182A2B",
            confirmButtonColor: "#ef4444",
          });
        } else {
          const message = isApiError(err) ? (err.detail || err.title || err.message) : (err instanceof Error ? err.message : "Não foi possível atualizar o status.");
          Swal.fire({
            icon: "error",
            title: "Erro na Operação",
            text: message,
            background: "#FFFFFF",
            color: "#182A2B",
            confirmButtonColor: "#ef4444",
          });
        }
      } finally {
        setActionLoadingId(null);
      }
    }
  }

  async function handleStaffCancel(bookingId: string) {
    if (!token) return;

    const confirm = await Swal.fire({
      title: "Cancelar Agendamento?",
      text: "Deseja realmente cancelar este agendamento como equipe? O horário será liberado.",
      icon: "warning",
      showCancelButton: true,
      confirmButtonText: "Sim, Cancelar",
      cancelButtonText: "Voltar",
      background: "#FFFFFF",
      color: "#182A2B",
      confirmButtonColor: "#ef4444",
      cancelButtonColor: "#3f3f46",
    });

    if (confirm.isConfirmed) {
      try {
        setActionLoadingId(bookingId);
        await cancelStaffBooking(token, orgId, bookingId);
        Swal.fire({
          icon: "success",
          title: "Agendamento Cancelado",
          text: "O agendamento foi cancelado com sucesso.",
          background: "#FFFFFF",
          color: "#182A2B",
          confirmButtonColor: "#10b981",
        });
        if (viewMode === "table") {
          // Atualização local de estado na visualização de tabela
          setBookings((prev) => {
            // Se o filtro de status estiver ativo e não for CANCELED, remove da lista
            if (filterStatus && filterStatus !== "CANCELED") {
              return prev.filter((b) => b.id !== bookingId);
            }
            return prev.map((b) =>
              b.id === bookingId
                ? {
                    ...b,
                    status: "CANCELED",
                    pendingCompletion: false,
                  }
                : b
            );
          });
        } else {
          // Visualização de calendário mantém refetch
          handleApplyFilters();
          if (currentRangeRef.current) {
            fetchCalendarData(currentRangeRef.current.startStr, currentRangeRef.current.endStr);
          }
        }
        setModalOpen(false);
      } catch (err: unknown) {
        if (isApiError(err) && err.status === 401) {
          Swal.fire({
            icon: "warning",
            title: "Sessão Expirada",
            text: "Sua sessão expirou. Faça login novamente.",
            background: "#FFFFFF",
            color: "#182A2B",
            confirmButtonColor: "#0F5257",
          }).then(() => router.push(`/login?next=/panel/${orgId}/bookings`));
        } else if (isApiError(err) && err.status === 422) {
          Swal.fire({
            icon: "error",
            title: "Cancelamento Não Permitido",
            text: err.detail || err.title || "Não é possível cancelar um agendamento que já foi finalizado.",
            background: "#FFFFFF",
            color: "#182A2B",
            confirmButtonColor: "#ef4444",
          });
        } else {
          const message = isApiError(err) ? (err.detail || err.title || err.message) : (err instanceof Error ? err.message : "Não foi possível cancelar o agendamento.");
          Swal.fire({
            icon: "error",
            title: "Erro ao Cancelar",
            text: message,
            background: "#FFFFFF",
            color: "#182A2B",
            confirmButtonColor: "#ef4444",
          });
        }
      } finally {
        setActionLoadingId(null);
      }
    }
  }

  function getStatusBadge(status: BookingAdminResponse["status"]) {
    switch (status) {
      case "CONFIRMED":
        return <span className="px-2 py-0.5 rounded text-xs font-medium bg-emerald-500/20 text-[var(--ok)] border border-emerald-500/30">Confirmado</span>;
      case "COMPLETED":
        return <span className="px-2 py-0.5 rounded text-xs font-medium bg-blue-500/20 text-blue-400 border border-blue-500/30">Concluído</span>;
      case "NO_SHOW":
        return <span className="px-2 py-0.5 rounded text-xs font-medium bg-amber-500/20 text-amber-400 border border-amber-500/30">Não Compareceu</span>;
      case "CANCELED":
        return <span className="px-2 py-0.5 rounded text-xs font-medium bg-zinc-700/40 text-[var(--muted)] border border-[var(--line)]">Cancelado</span>;
    }
  }

  // Current client timestamp for UX guidance
  const now = new Date();

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-[var(--ink)]">Agendamentos</h1>
          <p className="text-sm text-[var(--muted)] mt-0.5">
            Gestão operacional de agendamentos, clientes e controle de presença.
          </p>
        </div>

        {/* View Switcher: Calendar vs Table */}
        <div className="flex items-center gap-2 bg-[var(--surface)] border border-[var(--line)] p-1 rounded-[10px] self-start sm:self-auto">
          <button
            type="button"
            onClick={() => setViewMode("calendar")}
            className={`flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium transition ${
              viewMode === "calendar"
                ? "bg-[var(--brand)] text-white shadow-sm"
                : "text-[var(--muted)] hover:text-[var(--ink)]"
            }`}
          >
            <CalendarIcon size={13} strokeWidth={1.8} />
            Calendário
          </button>
          <button
            type="button"
            onClick={() => setViewMode("table")}
            className={`flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium transition ${
              viewMode === "table"
                ? "bg-[var(--brand)] text-white shadow-sm"
                : "text-[var(--muted)] hover:text-[var(--ink)]"
            }`}
          >
            <TableIcon size={13} strokeWidth={1.8} />
            Tabela
          </button>
        </div>
      </div>

      {/* Filter Bar */}
      <div className="p-4 rounded-[10px] border border-[var(--line)] bg-[var(--surface)] flex flex-wrap items-end gap-3">
        {isOwner && (
          <div className="w-full sm:w-auto min-w-[180px]">
            <label className="block text-xs font-medium text-[var(--muted)] mb-1">Profissional</label>
            <select
              value={filterProf}
              onChange={(e) => handleFilterProfChange(e.target.value)}
              className="w-full bg-[var(--surface)] border border-[var(--line)] rounded-lg px-3 py-1.5 text-xs text-[var(--ink)] focus:outline-none focus-visible:outline-2 focus-visible:outline-[var(--accent)]"
            >
              <option value="">Todos os Profissionais</option>
              {professionals.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name}
                </option>
              ))}
            </select>
          </div>
        )}

        <div className="w-full sm:w-auto min-w-[150px]">
          <label className="block text-xs font-medium text-[var(--muted)] mb-1">Status</label>
          <select
            value={filterStatus}
            onChange={(e) => handleFilterStatusChange(e.target.value)}
            className="w-full bg-[var(--surface)] border border-[var(--line)] rounded-lg px-3 py-1.5 text-xs text-[var(--ink)] focus:outline-none focus-visible:outline-2 focus-visible:outline-[var(--accent)]"
          >
            <option value="">Todos os Status</option>
            <option value="CONFIRMED">Confirmado</option>
            <option value="COMPLETED">Concluído</option>
            <option value="NO_SHOW">Não Compareceu</option>
            <option value="CANCELED">Cancelado</option>
          </select>
        </div>

        {viewMode === "table" && (
          <>
            <div className="w-full sm:w-auto min-w-[140px]">
              <label className="block text-xs font-medium text-[var(--muted)] mb-1">Data Inicial</label>
              <input
                type="date"
                value={filterStartDate}
                onChange={(e) => setFilterStartDate(e.target.value)}
                className="w-full bg-[var(--surface)] border border-[var(--line)] rounded-lg px-3 py-1.5 text-xs text-[var(--ink)] focus:outline-none focus-visible:outline-2 focus-visible:outline-[var(--accent)]"
              />
            </div>

            <div className="w-full sm:w-auto min-w-[140px]">
              <label className="block text-xs font-medium text-[var(--muted)] mb-1">Data Final</label>
              <input
                type="date"
                value={filterEndDate}
                onChange={(e) => setFilterEndDate(e.target.value)}
                className="w-full bg-[var(--surface)] border border-[var(--line)] rounded-lg px-3 py-1.5 text-xs text-[var(--ink)] focus:outline-none focus-visible:outline-2 focus-visible:outline-[var(--accent)]"
              />
            </div>

            <div className="flex gap-2 w-full sm:w-auto">
              <button
                onClick={handleApplyFilters}
                className="px-4 py-1.5 bg-[var(--brand)] hover:opacity-90 text-white rounded-lg text-xs font-semibold transition shadow-xs"
              >
                Filtrar
              </button>
              <button
                onClick={handleClearFilters}
                className="px-3 py-1.5 border border-[var(--line)] hover:bg-[var(--brand-soft)] text-[var(--ink)] rounded-lg text-xs font-medium transition"
              >
                Limpar
              </button>
            </div>
          </>
        )}

        {viewMode === "calendar" && (filterProf || filterStatus) && (
          <div className="flex items-center">
            <button
              onClick={() => {
                setFilterProf("");
                setFilterStatus("");
                if (currentRangeRef.current) {
                  fetchCalendarData(
                    currentRangeRef.current.startStr,
                    currentRangeRef.current.endStr,
                    "",
                    undefined,
                    undefined,
                    undefined,
                    undefined,
                    ""
                  );
                }
              }}
              className="px-3 py-1.5 border border-[var(--line)] hover:bg-[var(--brand-soft)] text-[var(--ink)] rounded-lg text-xs font-medium transition"
            >
              Limpar filtros
            </button>
          </div>
        )}
      </div>

      {/* Conditional rendering: Calendar view vs Table view */}
      {viewMode === "calendar" ? (
        <BookingCalendarView
          events={calendarEvents}
          loading={calendarLoading}
          onDatesSet={handleDatesSet}
          onEventClick={handleEventClick}
          professionals={professionals}
        />
      ) : (
        /* Bookings Table */
        loading ? (
          <div className="text-center py-12 text-sm text-[var(--muted)]">Carregando agendamentos...</div>
        ) : bookings.length === 0 ? (
          <div className="p-8 rounded-[10px] border border-[var(--line)] bg-[var(--surface)] text-center text-sm text-[var(--muted)]">
            Nenhum agendamento encontrado com os filtros selecionados.
          </div>
        ) : (
          <div className="border border-[var(--line)] rounded-[10px] overflow-x-auto bg-[var(--surface)]">
            <table className="w-full text-left text-xs text-[var(--ink)]">
              <thead className="bg-[var(--surface)] border-b border-[var(--line)] text-[var(--muted)] font-semibold uppercase text-[11px] tracking-wider">
                <tr>
                  <th className="py-3 px-4">Horário (SP)</th>
                  <th className="py-3 px-4">Cliente</th>
                  <th className="py-3 px-4">Serviço</th>
                  <th className="py-3 px-4">Profissional</th>
                  <th className="py-3 px-4">Valor</th>
                  <th className="py-3 px-4">Status</th>
                  <th className="py-3 px-4 text-right">Ações</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[var(--line)]">
                {bookings.map((b) => {
                  const actions = evaluateBookingActions(b, isOwner, currentUserProfId, new Date());

                  return (
                    <tr key={b.id} className="hover:bg-[var(--bg)] transition">
                      <td className="py-3.5 px-4 whitespace-nowrap">
                        <div className="font-semibold text-[var(--ink)]">{formatDateTimeSaoPaulo(b.startTime)}</div>
                        <div className="text-[11px] text-[var(--muted)] mt-0.5">Duração: {b.durationMinutes} min</div>
                      </td>

                      <td className="py-3.5 px-4">
                        <div className="font-medium text-[var(--ink)]">{b.customerName}</div>
                        {b.customerPhone ? (
                          <div className="text-[11px] text-[var(--ok)] mt-0.5">{b.customerPhone}</div>
                        ) : (
                          <div className="text-[11px] text-[var(--muted)] mt-0.5">{b.customerEmail}</div>
                        )}
                      </td>

                      <td className="py-3.5 px-4 font-medium text-[var(--ink)]">{b.serviceName}</td>

                      <td className="py-3.5 px-4 text-[var(--ink)]">{b.professionalName}</td>

                      <td className="py-3.5 px-4 font-medium text-[var(--ok)] whitespace-nowrap">
                        {formatMoney(b.priceCents)}
                      </td>

                      <td className="py-3.5 px-4 whitespace-nowrap">
                        <div className="flex flex-col gap-1 items-start">
                          {getStatusBadge(b.status)}
                          {/* pendingCompletion consumed directly from backend DTO, NO recalculation */}
                          {b.pendingCompletion && (
                            <span
                              title="Horário já encerrado mas ainda não concluído ou marcado como não comparecimento"
                              className="px-1.5 py-0.5 rounded text-[10px] font-medium bg-amber-500/20 text-amber-300 border border-amber-500/40"
                            >
                              ⚠️ Pendente de finalização
                            </span>
                          )}
                        </div>
                      </td>

                      <td className="py-3.5 px-4 text-right whitespace-nowrap">
                        {b.status === "CONFIRMED" ? (
                          <div className="flex items-center justify-end gap-1.5">
                            <button
                              onClick={() => handleUpdateStatus(b.id, "COMPLETED")}
                              disabled={actionLoadingId === b.id || !actions.canComplete}
                              title={actions.completeDisabledReason || "Concluir agendamento"}
                              className="px-2.5 py-1 rounded bg-emerald-600 hover:bg-emerald-700 text-white text-[11px] font-medium transition disabled:opacity-40 disabled:cursor-not-allowed"
                            >
                              Concluir
                            </button>
                            <button
                              onClick={() => handleUpdateStatus(b.id, "NO_SHOW")}
                              disabled={actionLoadingId === b.id || !actions.canNoShow}
                              title={actions.noShowDisabledReason || "Marcar cliente como não compareceu"}
                              className="px-2.5 py-1 rounded border border-amber-500/40 bg-amber-500/10 hover:bg-amber-500/20 text-amber-300 text-[11px] font-medium transition disabled:opacity-40 disabled:cursor-not-allowed"
                            >
                              Não Compareceu
                            </button>
                            <button
                              onClick={() => handleStaffCancel(b.id)}
                              disabled={actionLoadingId === b.id || !actions.canCancel}
                              title={actions.cancelDisabledReason || "Cancelar agendamento"}
                              className="px-2.5 py-1 rounded border border-rose-500/30 bg-rose-500/10 hover:bg-rose-500/20 text-rose-400 text-[11px] font-medium transition disabled:opacity-40 disabled:cursor-not-allowed"
                            >
                              Cancelar
                            </button>
                          </div>
                        ) : (
                          <span className="text-[11px] text-[var(--muted)]">Finalizado</span>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )
      )}

      {/* Booking Details Modal */}
      <BookingDetailsModal
        booking={selectedBookingForModal}
        isOpen={modalOpen}
        onClose={() => setModalOpen(false)}
        isOwner={isOwner}
        currentUserProfId={currentUserProfId}
        onUpdateStatus={handleUpdateStatus}
        onCancelBooking={handleStaffCancel}
        actionLoadingId={actionLoadingId}
      />
    </div>
  );
}



