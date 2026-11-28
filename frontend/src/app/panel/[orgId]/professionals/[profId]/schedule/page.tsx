"use client";

import { useEffect, useState } from "react";
import { useParams } from "next/navigation";
import Link from "next/link";
import Swal from "sweetalert2";
import { createClient } from "@/lib/supabase/client";
import { getOrganization } from "@/lib/api/organizations";
import {
  Professional,
  WorkingHourInterval,
  getCurrentUser,
  getProfessional,
  getWorkingHours,
  updateWorkingHours,
} from "@/lib/api/professionals";
import { listTimeOffs, createTimeOff, deleteTimeOff, TimeOffResponse } from "@/lib/api/timeOff";
import { formatDateTimeSaoPaulo, parseSaoPauloToIsoInstant } from "@/lib/date";
import { ArrowLeft, Clock, Plus, Trash2, CalendarX2 } from "lucide-react";

interface DayConfig {
  dayOfWeek: number;
  label: string;
}

const DAYS_OF_WEEK: DayConfig[] = [
  { dayOfWeek: 1, label: "Segunda-feira" },
  { dayOfWeek: 2, label: "Terça-feira" },
  { dayOfWeek: 3, label: "Quarta-feira" },
  { dayOfWeek: 4, label: "Quinta-feira" },
  { dayOfWeek: 5, label: "Sexta-feira" },
  { dayOfWeek: 6, label: "Sábado" },
  { dayOfWeek: 7, label: "Domingo" },
];

export default function ProfessionalSchedulePage() {
  const params = useParams();
  const orgId = params.orgId as string;
  const profId = params.profId as string;

  const [token, setToken] = useState<string | null>(null);
  const [professional, setProfessional] = useState<Professional | null>(null);
  const [intervals, setIntervals] = useState<WorkingHourInterval[]>([]);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [canEdit, setCanEdit] = useState(false);

  // Time off states
  const [timeOffs, setTimeOffs] = useState<TimeOffResponse[]>([]);
  const [loadingTimeOffs, setLoadingTimeOffs] = useState(false);
  const [newTimeOffStart, setNewTimeOffStart] = useState("");
  const [newTimeOffEnd, setNewTimeOffEnd] = useState("");
  const [newTimeOffReason, setNewTimeOffReason] = useState("");
  const [creatingTimeOff, setCreatingTimeOff] = useState(false);

  async function loadTimeOffs(authToken: string) {
    setLoadingTimeOffs(true);
    try {
      const data = await listTimeOffs(authToken, orgId, profId);
      setTimeOffs(data || []);
    } catch {
      // ignore
    } finally {
      setLoadingTimeOffs(false);
    }
  }

  async function loadData() {
    setLoading(true);
    try {
      const supabase = createClient();
      const {
        data: { session },
      } = await supabase.auth.getSession();
      if (!session?.access_token) return;

      setToken(session.access_token);

      const [orgData, profData, scheduleData, userProfile] = await Promise.all([
        getOrganization(session.access_token, orgId),
        getProfessional(orgId, profId, session.access_token),
        getWorkingHours(orgId, profId, session.access_token),
        getCurrentUser(session.access_token),
      ]);

      const isOrgOwner = orgData.role === "OWNER";
      const isSelf = profData.userId === userProfile.id;

      setCanEdit(isOrgOwner || isSelf);
      setProfessional(profData);
      setIntervals(scheduleData.intervals || []);

      loadTimeOffs(session.access_token);
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : "Erro ao carregar horários";
      Swal.fire({
        icon: "error",
        title: "Erro",
        text: message,
      });
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    if (orgId && profId) {
      loadData();
    }
  }, [orgId, profId]);

  function getIntervalsForDay(dayOfWeek: number) {
    return intervals
      .map((item, index) => ({ item, index }))
      .filter(({ item }) => item.dayOfWeek === dayOfWeek);
  }

  function handleAddInterval(dayOfWeek: number) {
    setIntervals((prev) => [
      ...prev,
      { dayOfWeek, startTime: "09:00", endTime: "18:00" },
    ]);
  }

  function handleRemoveInterval(indexToRemove: number) {
    setIntervals((prev) => prev.filter((_, idx) => idx !== indexToRemove));
  }

  function handleUpdateIntervalTime(
    index: number,
    field: "startTime" | "endTime",
    value: string
  ) {
    setIntervals((prev) =>
      prev.map((item, idx) => (idx === index ? { ...item, [field]: value } : item))
    );
  }

  async function handleSaveSchedule() {
    if (!token) return;

    for (const item of intervals) {
      if (item.startTime >= item.endTime) {
        Swal.fire({
          icon: "warning",
          title: "Horário Inválido",
          text: `O horário inicial (${item.startTime}) deve ser anterior ao final (${item.endTime}).`,
        });
        return;
      }
    }

    try {
      setSaving(true);
      await updateWorkingHours(orgId, profId, intervals, token);
      Swal.fire({
        icon: "success",
        title: "Sucesso",
        text: "Grade de horários atualizada com sucesso!",
      });
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : "Erro ao atualizar a grade semanal. Verifique se há sobreposição.";
      Swal.fire({
        icon: "error",
        title: "Erro ao salvar",
        text: message,
      });
    } finally {
      setSaving(false);
    }
  }

  async function handleCreateTimeOff(e: React.FormEvent) {
    e.preventDefault();
    if (!token) return;

    if (!newTimeOffStart || !newTimeOffEnd) {
      Swal.fire({
        icon: "warning",
        title: "Campos Obrigatórios",
        text: "Informe a data/hora inicial e final do bloqueio.",
      });
      return;
    }

    if (newTimeOffStart >= newTimeOffEnd) {
      Swal.fire({
        icon: "warning",
        title: "Intervalo Inválido",
        text: "A data/hora inicial deve ser anterior à data/hora final.",
      });
      return;
    }

    try {
      setCreatingTimeOff(true);
      const startIso = parseSaoPauloToIsoInstant(newTimeOffStart);
      const endIso = parseSaoPauloToIsoInstant(newTimeOffEnd);

      await createTimeOff(token, orgId, profId, {
        startDateTime: startIso,
        endDateTime: endIso,
        reason: newTimeOffReason.trim() || undefined,
      });

      Swal.fire({
        icon: "success",
        title: "Bloqueio Criado",
        text: "O período de indisponibilidade foi registrado com sucesso.",
      });

      setNewTimeOffStart("");
      setNewTimeOffEnd("");
      setNewTimeOffReason("");
      loadTimeOffs(token);
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : "Não foi possível cadastrar o time off. Verifique se há conflito com agendamentos confirmados.";
      Swal.fire({
        icon: "error",
        title: "Erro ao criar bloqueio",
        text: message,
      });
    } finally {
      setCreatingTimeOff(false);
    }
  }

  async function handleDeleteTimeOff(timeOffId: string) {
    if (!token) return;

    const confirm = await Swal.fire({
      title: "Remover Bloqueio?",
      text: "Deseja realmente excluir este período de indisponibilidade? Os horários voltarão a ficar livres.",
      icon: "warning",
      showCancelButton: true,
      confirmButtonText: "Sim, Remover",
      cancelButtonText: "Cancelar",
    });

    if (confirm.isConfirmed) {
      try {
        await deleteTimeOff(token, orgId, profId, timeOffId);
        Swal.fire({
          icon: "success",
          title: "Bloqueio Removido",
          text: "O período foi liberado com sucesso.",
        });
        loadTimeOffs(token);
      } catch (err: unknown) {
        const message = err instanceof Error ? err.message : "Erro ao remover bloqueio.";
        Swal.fire({
          icon: "error",
          title: "Erro",
          text: message,
        });
      }
    }
  }

  return (
    <div className="space-y-8 max-w-4xl mx-auto">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <div className="flex items-center gap-2 text-xs text-[var(--muted)] mb-1">
            <Link
              href={`/panel/${orgId}/professionals`}
              className="inline-flex items-center gap-1 text-[var(--brand)] font-semibold hover:underline"
            >
              <ArrowLeft size={13} strokeWidth={2} />
              <span>Voltar aos Profissionais</span>
            </Link>
          </div>
          <h1 className="text-2xl font-bold tracking-tight text-[var(--ink)]">
            Horários de Atendimento & Bloqueios
          </h1>
          <p className="text-sm text-[var(--muted)] mt-0.5">
            Profissional: <strong className="text-[var(--ink)]">{professional?.name || "Carregando..."}</strong>
          </p>
        </div>

        {canEdit && (
          <button
            onClick={handleSaveSchedule}
            disabled={saving || loading}
            className="self-start sm:self-auto px-5 py-2.5 bg-[var(--accent)] hover:opacity-90 text-white rounded-lg text-sm font-semibold transition disabled:opacity-50 shadow-sm cursor-pointer"
          >
            {saving ? "Salvando..." : "Salvar Grade Semanal"}
          </button>
        )}
      </div>

      {/* Section 1: Weekly Working Hours */}
      {loading ? (
        <div className="p-8 text-center text-[var(--muted)] text-xs">
          <span className="w-2 h-2 rounded-full bg-[var(--brand)] animate-ping inline-block mr-2" />
          Carregando grade semanal...
        </div>
      ) : (
        <div className="space-y-4">
          <div className="flex items-center gap-2">
            <Clock size={18} strokeWidth={1.8} className="text-[var(--brand)]" />
            <h2 className="text-base font-bold text-[var(--ink)]">Grade de Horários Semanais</h2>
          </div>

          {DAYS_OF_WEEK.map((day) => {
            const dayIntervals = getIntervalsForDay(day.dayOfWeek);

            return (
              <div
                key={day.dayOfWeek}
                className="p-5 rounded-[12px] border border-[var(--line)] bg-[var(--surface)] space-y-3 shadow-xs"
              >
                <div className="flex items-center justify-between">
                  <h3 className="text-sm font-bold text-[var(--ink)]">{day.label}</h3>
                  {canEdit && (
                    <button
                      type="button"
                      onClick={() => handleAddInterval(day.dayOfWeek)}
                      className="inline-flex items-center gap-1 text-xs text-[var(--brand)] hover:underline font-semibold cursor-pointer"
                    >
                      <Plus size={13} strokeWidth={2} />
                      Adicionar Intervalo
                    </button>
                  )}
                </div>

                {dayIntervals.length === 0 ? (
                  <p className="text-xs text-[var(--muted)] italic">Folga / Sem expediente</p>
                ) : (
                  <div className="space-y-2">
                    {dayIntervals.map(({ item, index }) => (
                      <div
                        key={index}
                        className="flex items-center gap-3 bg-[var(--bg)] p-2.5 rounded-lg border border-[var(--line)]"
                      >
                        <div className="flex items-center gap-2 text-xs text-[var(--ink)] font-medium">
                          <span className="text-[var(--muted)]">De:</span>
                          <input
                            type="time"
                            value={item.startTime}
                            disabled={!canEdit}
                            onChange={(e) =>
                              handleUpdateIntervalTime(index, "startTime", e.target.value)
                            }
                            className="bg-[var(--surface)] border border-[var(--line)] rounded px-2.5 py-1 text-[var(--ink)] text-xs focus:outline-none focus:border-[var(--brand)] disabled:opacity-60"
                          />
                          <span className="text-[var(--muted)]">Até:</span>
                          <input
                            type="time"
                            value={item.endTime}
                            disabled={!canEdit}
                            onChange={(e) =>
                              handleUpdateIntervalTime(index, "endTime", e.target.value)
                            }
                            className="bg-[var(--surface)] border border-[var(--line)] rounded px-2.5 py-1 text-[var(--ink)] text-xs focus:outline-none focus:border-[var(--brand)] disabled:opacity-60"
                          />
                        </div>

                        {canEdit && (
                          <button
                            type="button"
                            onClick={() => handleRemoveInterval(index)}
                            className="ml-auto inline-flex items-center gap-1 text-xs text-rose-600 hover:text-rose-700 font-semibold transition cursor-pointer"
                          >
                            <Trash2 size={13} strokeWidth={1.8} />
                            <span>Remover</span>
                          </button>
                        )}
                      </div>
                    ))}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}

      {/* Section 2: Time Off / Blocked Periods */}
      <div className="pt-6 border-t border-[var(--line)] space-y-4">
        <div>
          <div className="flex items-center gap-2">
            <CalendarX2 size={18} strokeWidth={1.8} className="text-[var(--brand)]" />
            <h2 className="text-base font-bold text-[var(--ink)]">Bloqueios e Ausências (Time Off)</h2>
          </div>
          <p className="text-xs text-[var(--muted)] mt-0.5">
            Períodos em que o profissional estará ausente (férias, consultas, imprevistos). Horários inclusos serão bloqueados na página pública.
          </p>
        </div>

        {canEdit && (
          <form
            onSubmit={handleCreateTimeOff}
            className="p-5 rounded-[12px] border border-[var(--line)] bg-[var(--surface)] grid grid-cols-1 sm:grid-cols-3 gap-3 items-end shadow-xs"
          >
            <div>
              <label className="block text-xs font-semibold text-[var(--ink)] mb-1">
                Início (Horário de Brasília) <span className="text-rose-500">*</span>
              </label>
              <input
                type="datetime-local"
                value={newTimeOffStart}
                onChange={(e) => setNewTimeOffStart(e.target.value)}
                className="w-full bg-[var(--surface)] border border-[var(--line)] rounded-lg px-3 py-1.5 text-xs text-[var(--ink)] focus:outline-none focus:border-[var(--brand)]"
              />
            </div>

            <div>
              <label className="block text-xs font-semibold text-[var(--ink)] mb-1">
                Término (Horário de Brasília) <span className="text-rose-500">*</span>
              </label>
              <input
                type="datetime-local"
                value={newTimeOffEnd}
                onChange={(e) => setNewTimeOffEnd(e.target.value)}
                className="w-full bg-[var(--surface)] border border-[var(--line)] rounded-lg px-3 py-1.5 text-xs text-[var(--ink)] focus:outline-none focus:border-[var(--brand)]"
              />
            </div>

            <div>
              <label className="block text-xs font-semibold text-[var(--ink)] mb-1">Motivo (Opcional)</label>
              <input
                type="text"
                placeholder="Ex: Consulta médica, Férias"
                value={newTimeOffReason}
                onChange={(e) => setNewTimeOffReason(e.target.value)}
                className="w-full bg-[var(--surface)] border border-[var(--line)] rounded-lg px-3 py-1.5 text-xs text-[var(--ink)] focus:outline-none focus:border-[var(--brand)]"
              />
            </div>

            <div className="sm:col-span-3 flex justify-end pt-2">
              <button
                type="submit"
                disabled={creatingTimeOff}
                className="inline-flex items-center gap-1.5 px-4 py-2 bg-[var(--brand)] hover:opacity-90 text-white rounded-lg text-xs font-semibold transition disabled:opacity-50 cursor-pointer shadow-xs"
              >
                <Plus size={14} strokeWidth={2} />
                <span>{creatingTimeOff ? "Adicionando..." : "Adicionar Período de Bloqueio"}</span>
              </button>
            </div>
          </form>
        )}

        {/* Time Off List */}
        {loadingTimeOffs ? (
          <div className="text-center py-6 text-xs text-[var(--muted)]">Carregando bloqueios...</div>
        ) : timeOffs.length === 0 ? (
          <div className="p-6 rounded-[12px] border border-[var(--line)] bg-[var(--surface)] text-center text-xs text-[var(--muted)]">
            Nenhum período de ausência/bloqueio cadastrado para este profissional.
          </div>
        ) : (
          <div className="divide-y divide-[var(--line)] border border-[var(--line)] rounded-[12px] bg-[var(--surface)] overflow-hidden text-xs shadow-xs">
            {timeOffs.map((to) => (
              <div key={to.id} className="p-4 flex items-center justify-between gap-3">
                <div className="space-y-0.5">
                  <div className="font-semibold text-[var(--ink)]">
                    {formatDateTimeSaoPaulo(to.startDateTime)} até {formatDateTimeSaoPaulo(to.endDateTime)}
                  </div>
                  {to.reason ? (
                    <div className="text-[var(--muted)]">{to.reason}</div>
                  ) : (
                    <div className="text-[var(--muted)] italic">Sem motivo informado</div>
                  )}
                </div>

                {canEdit && (
                  <button
                    onClick={() => handleDeleteTimeOff(to.id)}
                    className="inline-flex items-center gap-1 px-3 py-1 text-xs rounded-lg border border-rose-200 bg-rose-50 hover:bg-rose-100 text-rose-700 font-semibold transition cursor-pointer"
                  >
                    <Trash2 size={12} strokeWidth={1.8} />
                    <span>Excluir</span>
                  </button>
                )}
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}