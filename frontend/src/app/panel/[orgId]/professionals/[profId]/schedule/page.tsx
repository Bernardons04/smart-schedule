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
    } catch (err: any) {
      // ignore or show toast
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

      // Fetch all data in parallel, including internal user profile for identity check
      const [orgData, profData, scheduleData, userProfile] = await Promise.all([
        getOrganization(session.access_token, orgId),
        getProfessional(orgId, profId, session.access_token),
        getWorkingHours(orgId, profId, session.access_token),
        getCurrentUser(session.access_token),
      ]);

      const isOrgOwner = orgData.role === "OWNER";
      // Compare public.users.id (userProfile.id) with professional.userId — same domain
      const isSelf = profData.userId === userProfile.id;

      setCanEdit(isOrgOwner || isSelf);
      setProfessional(profData);
      setIntervals(scheduleData.intervals || []);

      loadTimeOffs(session.access_token);
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro",
        text: err.message || "Erro ao carregar horários",
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#10b981",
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
          background: "#18181b",
          color: "#fff",
          confirmButtonColor: "#10b981",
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
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#10b981",
      });
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro ao salvar",
        text: err.message || "Erro ao atualizar a grade semanal. Verifique se há sobreposição.",
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#ef4444",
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
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#3b82f6",
      });
      return;
    }

    if (newTimeOffStart >= newTimeOffEnd) {
      Swal.fire({
        icon: "warning",
        title: "Intervalo Inválido",
        text: "A data/hora inicial deve ser anterior à data/hora final.",
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#3b82f6",
      });
      return;
    }

    try {
      setCreatingTimeOff(true);
      // Parse deterministic wall-clock time in America/Sao_Paulo into UTC ISO Instant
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
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#10b981",
      });

      setNewTimeOffStart("");
      setNewTimeOffEnd("");
      setNewTimeOffReason("");
      loadTimeOffs(token);
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro ao criar bloqueio",
        text: err.message || "Não foi possível cadastrar o time off. Verifique se há conflito com agendamentos confirmados.",
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#ef4444",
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
      background: "#18181b",
      color: "#fff",
      confirmButtonColor: "#ef4444",
      cancelButtonColor: "#3f3f46",
    });

    if (confirm.isConfirmed) {
      try {
        await deleteTimeOff(token, orgId, profId, timeOffId);
        Swal.fire({
          icon: "success",
          title: "Bloqueio Removido",
          text: "O período foi liberado com sucesso.",
          background: "#18181b",
          color: "#fff",
          confirmButtonColor: "#10b981",
        });
        loadTimeOffs(token);
      } catch (err: any) {
        Swal.fire({
          icon: "error",
          title: "Erro",
          text: err.message || "Erro ao remover bloqueio.",
          background: "#18181b",
          color: "#fff",
          confirmButtonColor: "#ef4444",
        });
      }
    }
  }

  return (
    <div className="space-y-8 max-w-4xl">
      <div className="flex items-center justify-between">
        <div>
          <div className="flex items-center gap-2 text-xs text-zinc-400 mb-1">
            <Link href={`/panel/${orgId}/professionals`} className="hover:text-white transition">
              ← Voltar aos Profissionais
            </Link>
          </div>
          <h1 className="text-2xl font-bold tracking-tight text-white">
            Horários de Atendimento & Bloqueios
          </h1>
          <p className="text-sm text-zinc-400 mt-1">
            Profissional: <strong className="text-zinc-200">{professional?.name || "Carregando..."}</strong>
          </p>
        </div>

        {canEdit && (
          <button
            onClick={handleSaveSchedule}
            disabled={saving || loading}
            className="px-5 py-2.5 bg-emerald-600 hover:bg-emerald-500 text-white rounded-lg text-sm font-semibold transition-colors disabled:opacity-50"
          >
            {saving ? "Salvando..." : "Salvar Grade Semanal"}
          </button>
        )}
      </div>

      {/* Section 1: Weekly Working Hours */}
      {loading ? (
        <div className="p-8 text-center text-zinc-500">Carregando grade semanal...</div>
      ) : (
        <div className="space-y-4">
          <h2 className="text-base font-semibold text-white">Grade de Horários Semanais</h2>
          {DAYS_OF_WEEK.map((day) => {
            const dayIntervals = getIntervalsForDay(day.dayOfWeek);

            return (
              <div
                key={day.dayOfWeek}
                className="p-5 rounded-xl border border-zinc-800 bg-zinc-900/40 space-y-3"
              >
                <div className="flex items-center justify-between">
                  <h3 className="text-sm font-semibold text-white">{day.label}</h3>
                  {canEdit && (
                    <button
                      type="button"
                      onClick={() => handleAddInterval(day.dayOfWeek)}
                      className="text-xs text-emerald-400 hover:text-emerald-300 font-medium"
                    >
                      + Adicionar Intervalo
                    </button>
                  )}
                </div>

                {dayIntervals.length === 0 ? (
                  <p className="text-xs text-zinc-500 italic">Folga / Sem expediente</p>
                ) : (
                  <div className="space-y-2">
                    {dayIntervals.map(({ item, index }) => (
                      <div
                        key={index}
                        className="flex items-center gap-3 bg-zinc-800/40 p-2.5 rounded-lg border border-zinc-800"
                      >
                        <div className="flex items-center gap-2 text-xs text-zinc-300">
                          <span>De:</span>
                          <input
                            type="time"
                            value={item.startTime}
                            disabled={!canEdit}
                            onChange={(e) =>
                              handleUpdateIntervalTime(index, "startTime", e.target.value)
                            }
                            className="bg-zinc-800 border border-zinc-700 rounded px-2 py-1 text-white text-xs focus:outline-none focus:border-emerald-500 disabled:opacity-60"
                          />
                          <span>Até:</span>
                          <input
                            type="time"
                            value={item.endTime}
                            disabled={!canEdit}
                            onChange={(e) =>
                              handleUpdateIntervalTime(index, "endTime", e.target.value)
                            }
                            className="bg-zinc-800 border border-zinc-700 rounded px-2 py-1 text-white text-xs focus:outline-none focus:border-emerald-500 disabled:opacity-60"
                          />
                        </div>

                        {canEdit && (
                          <button
                            type="button"
                            onClick={() => handleRemoveInterval(index)}
                            className="ml-auto text-xs text-red-400 hover:text-red-300 transition-colors"
                          >
                            Remover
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
      <div className="pt-6 border-t border-zinc-800/80 space-y-4">
        <div>
          <h2 className="text-base font-semibold text-white">Bloqueios e Ausências (Time Off)</h2>
          <p className="text-xs text-zinc-400 mt-0.5">
            Períodos em que o profissional estará ausente (férias, consultas, imprevistos). Horários inclusos serão bloqueados na página pública.
          </p>
        </div>

        {canEdit && (
          <form
            onSubmit={handleCreateTimeOff}
            className="p-4 rounded-xl border border-zinc-800 bg-zinc-900/60 grid grid-cols-1 sm:grid-cols-3 gap-3 items-end"
          >
            <div>
              <label className="block text-xs font-medium text-zinc-400 mb-1">
                Início (Horário de Brasília) <span className="text-rose-400">*</span>
              </label>
              <input
                type="datetime-local"
                value={newTimeOffStart}
                onChange={(e) => setNewTimeOffStart(e.target.value)}
                className="w-full bg-zinc-900 border border-zinc-700 rounded-lg px-3 py-1.5 text-xs text-white focus:outline-none focus:border-blue-500"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-zinc-400 mb-1">
                Término (Horário de Brasília) <span className="text-rose-400">*</span>
              </label>
              <input
                type="datetime-local"
                value={newTimeOffEnd}
                onChange={(e) => setNewTimeOffEnd(e.target.value)}
                className="w-full bg-zinc-900 border border-zinc-700 rounded-lg px-3 py-1.5 text-xs text-white focus:outline-none focus:border-blue-500"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-zinc-400 mb-1">Motivo (Opcional)</label>
              <input
                type="text"
                placeholder="Ex: Consulta médica, Férias"
                value={newTimeOffReason}
                onChange={(e) => setNewTimeOffReason(e.target.value)}
                className="w-full bg-zinc-900 border border-zinc-700 rounded-lg px-3 py-1.5 text-xs text-white focus:outline-none focus:border-blue-500"
              />
            </div>

            <div className="sm:col-span-3 flex justify-end pt-1">
              <button
                type="submit"
                disabled={creatingTimeOff}
                className="px-4 py-2 bg-blue-600 hover:bg-blue-500 text-white rounded-lg text-xs font-medium transition disabled:opacity-50"
              >
                {creatingTimeOff ? "Adicionando..." : "+ Adicionar Período de Bloqueio"}
              </button>
            </div>
          </form>
        )}

        {/* Time Off List */}
        {loadingTimeOffs ? (
          <div className="text-center py-6 text-xs text-zinc-500">Carregando bloqueios...</div>
        ) : timeOffs.length === 0 ? (
          <div className="p-5 rounded-xl border border-zinc-800 bg-zinc-900/40 text-center text-xs text-zinc-500">
            Nenhum período de ausência/bloqueio cadastrado para este profissional.
          </div>
        ) : (
          <div className="divide-y divide-zinc-800 border border-zinc-800 rounded-xl bg-zinc-900/40 overflow-hidden text-xs">
            {timeOffs.map((to) => (
              <div key={to.id} className="p-3.5 flex items-center justify-between gap-3">
                <div className="space-y-0.5">
                  <div className="font-semibold text-white">
                    {formatDateTimeSaoPaulo(to.startDateTime)} até {formatDateTimeSaoPaulo(to.endDateTime)}
                  </div>
                  {to.reason ? (
                    <div className="text-zinc-400">{to.reason}</div>
                  ) : (
                    <div className="text-zinc-500 italic">Sem motivo informado</div>
                  )}
                </div>

                {canEdit && (
                  <button
                    onClick={() => handleDeleteTimeOff(to.id)}
                    className="px-2.5 py-1 text-xs rounded border border-rose-500/30 bg-rose-500/10 hover:bg-rose-500/20 text-rose-400 font-medium transition"
                  >
                    Excluir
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
