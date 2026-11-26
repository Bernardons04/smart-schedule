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

  const [professional, setProfessional] = useState<Professional | null>(null);
  const [intervals, setIntervals] = useState<WorkingHourInterval[]>([]);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [canEdit, setCanEdit] = useState(false);

  async function loadData() {
    setLoading(true);
    try {
      const supabase = createClient();
      const {
        data: { session },
      } = await supabase.auth.getSession();
      if (!session?.access_token) return;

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
    targetIndex: number,
    field: "startTime" | "endTime",
    val: string
  ) {
    setIntervals((prev) =>
      prev.map((interval, idx) => {
        if (idx !== targetIndex) return interval;
        return {
          ...interval,
          [field]: val,
        };
      })
    );
  }

  function validateIntervalsClient(list: WorkingHourInterval[]): string | null {
    // 1. Início < Fim (open interval [start, end))
    for (const it of list) {
      if (it.startTime >= it.endTime) {
        return `Horário inválido: início (${it.startTime}) deve ser anterior ao fim (${it.endTime}).`;
      }
    }

    // 2. Sobreposição no mesmo dia (adjacentes permitidos)
    for (let day = 1; day <= 7; day++) {
      const dayList = list
        .filter((it) => it.dayOfWeek === day)
        .sort((a, b) => a.startTime.localeCompare(b.startTime));

      for (let i = 0; i < dayList.length - 1; i++) {
        const cur = dayList[i];
        const next = dayList[i + 1];
        if (cur.endTime > next.startTime) {
          const dayName = DAYS_OF_WEEK.find((d) => d.dayOfWeek === day)?.label;
          return `Sobreposição detectada em ${dayName}: [${cur.startTime} - ${cur.endTime}] conflita com [${next.startTime} - ${next.endTime}]. Intervalos adjacentes são permitidos, mas sobreposições não.`;
        }
      }
    }

    return null;
  }

  async function handleSaveSchedule() {
    const errorMsg = validateIntervalsClient(intervals);
    if (errorMsg) {
      Swal.fire({
        icon: "warning",
        title: "Grade Inválida",
        text: errorMsg,
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#10b981",
      });
      return;
    }

    if (intervals.length === 0) {
      const confirmEmpty = await Swal.fire({
        icon: "warning",
        title: "Grade sem horários",
        text: "Salvar uma grade de horários vazia desativará automaticamente o profissional no sistema de agendamento. Deseja continuar?",
        showCancelButton: true,
        confirmButtonText: "Sim, salvar sem horários",
        cancelButtonText: "Cancelar",
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#ef4444",
        cancelButtonColor: "#3f3f46",
      });

      if (!confirmEmpty.isConfirmed) return;
    }

    setSaving(true);
    try {
      const supabase = createClient();
      const {
        data: { session },
      } = await supabase.auth.getSession();
      if (!session?.access_token) return;

      const updated = await updateWorkingHours(
        orgId,
        profId,
        intervals,
        session.access_token
      );

      setIntervals(updated.intervals || []);

      Swal.fire({
        icon: "success",
        title: "Sucesso!",
        text: "Horários de trabalho atualizados com sucesso.",
        timer: 1800,
        showConfirmButton: false,
        background: "#18181b",
        color: "#fff",
      });

      loadData();
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro ao salvar",
        text: err.message || "Erro ao atualizar grade de horários",
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#10b981",
      });
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="max-w-4xl mx-auto space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <div className="flex items-center gap-2 mb-1">
            <Link
              href={`/panel/${orgId}/professionals`}
              className="text-xs text-zinc-400 hover:text-white transition-colors"
            >
              ← Voltar para Profissionais
            </Link>
          </div>
          <h1 className="text-2xl font-bold text-white mb-1">
            Horários de Trabalho {professional ? `— ${professional.name}` : ""}
          </h1>
          <p className="text-sm text-zinc-400">
            Configure os intervalos semanais em que o profissional estará disponível para atendimentos.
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

      {loading ? (
        <div className="p-8 text-center text-zinc-500">Carregando grade semanal...</div>
      ) : (
        <div className="space-y-4">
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
    </div>
  );
}
