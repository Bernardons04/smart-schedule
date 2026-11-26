"use client";

import { useEffect, useState } from "react";
import { useParams, useRouter } from "next/navigation";
import Image from "next/image";
import Link from "next/link";
import Swal from "sweetalert2";
import { createClient } from "@/lib/supabase/client";
import { getOrganization } from "@/lib/api/organizations";
import { Service, listServices, formatPriceBRL } from "@/lib/api/services";
import {
  Professional,
  UserProfile,
  getCurrentUser,
  listProfessionals,
  updateProfessional,
  syncProfessionalServices,
} from "@/lib/api/professionals";

export default function ProfessionalsPage() {
  const params = useParams();
  const router = useRouter();
  const orgId = params.orgId as string;

  const [professionals, setProfessionals] = useState<Professional[]>([]);
  const [services, setServices] = useState<Service[]>([]);
  /**
   * currentUserProfile.id == public.users.id — same domain as professional.userId.
   * NOT the same as session.user.id which is auth.users.id.
   */
  const [currentUserProfile, setCurrentUserProfile] = useState<UserProfile | null>(null);
  const [isOwner, setIsOwner] = useState(false);
  const [loading, setLoading] = useState(true);

  // Modal de Edição (Bio & Status)
  const [isEditModalOpen, setIsEditModalOpen] = useState(false);
  const [targetProf, setTargetProf] = useState<Professional | null>(null);
  const [bioInput, setBioInput] = useState("");
  const [activeInput, setActiveInput] = useState(false);
  const [savingProf, setSavingProf] = useState(false);

  // Modal de Associação de Serviços
  const [isServicesModalOpen, setIsServicesModalOpen] = useState(false);
  const [selectedServiceIds, setSelectedServiceIds] = useState<string[]>([]);
  const [syncingServices, setSyncingServices] = useState(false);

  async function loadData() {
    setLoading(true);
    try {
      const supabase = createClient();
      const {
        data: { session },
      } = await supabase.auth.getSession();
      if (!session?.access_token) return;

      // Fetch internal user profile to get public.users.id for identity comparison
      const [orgData, profsData, servicesData, userProfile] = await Promise.all([
        getOrganization(session.access_token, orgId),
        listProfessionals(orgId, session.access_token),
        listServices(orgId, session.access_token),
        getCurrentUser(session.access_token),
      ]);

      setIsOwner(orgData.role === "OWNER");
      setProfessionals(profsData);
      setServices(servicesData);
      setCurrentUserProfile(userProfile);
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro",
        text: err.message || "Erro ao carregar colaboradores",
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#10b981",
      });
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    if (orgId) {
      loadData();
    }
  }, [orgId]);

  /**
   * Determines if the current user can manage the given professional.
   * OWNER can manage all; COLLABORATOR can only manage their own profile.
   * Comparison uses public.users.id (UserProfile.id == Professional.userId).
   */
  function canManage(prof: Professional) {
    if (isOwner) return true;
    if (!currentUserProfile) return false;
    return prof.userId === currentUserProfile.id;
  }

  function handleOpenEditModal(prof: Professional) {
    setTargetProf(prof);
    setBioInput(prof.bio || "");
    setActiveInput(prof.isActive);
    setIsEditModalOpen(true);
  }

  function handleOpenServicesModal(prof: Professional) {
    setTargetProf(prof);
    setSelectedServiceIds([...prof.serviceIds]);
    setIsServicesModalOpen(true);
  }

  async function handleSaveProfessional(e: React.FormEvent) {
    e.preventDefault();
    if (!targetProf) return;

    setSavingProf(true);
    try {
      const supabase = createClient();
      const {
        data: { session },
      } = await supabase.auth.getSession();
      if (!session?.access_token) return;

      await updateProfessional(
        orgId,
        targetProf.id,
        {
          bio: bioInput.trim() || undefined,
          isActive: activeInput,
        },
        session.access_token
      );

      Swal.fire({
        icon: "success",
        title: "Sucesso!",
        text: "Dados do profissional atualizados.",
        timer: 1500,
        showConfirmButton: false,
        background: "#18181b",
        color: "#fff",
      });

      setIsEditModalOpen(false);
      loadData();
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro",
        text: err.message || "Erro ao atualizar profissional",
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#10b981",
      });
    } finally {
      setSavingProf(false);
    }
  }

  async function handleSaveServices(e: React.FormEvent) {
    e.preventDefault();
    if (!targetProf) return;

    setSyncingServices(true);
    try {
      const supabase = createClient();
      const {
        data: { session },
      } = await supabase.auth.getSession();
      if (!session?.access_token) return;

      await syncProfessionalServices(
        orgId,
        targetProf.id,
        selectedServiceIds,
        session.access_token
      );

      Swal.fire({
        icon: "success",
        title: "Sucesso!",
        text: "Serviços associados atualizados com sucesso.",
        timer: 1500,
        showConfirmButton: false,
        background: "#18181b",
        color: "#fff",
      });

      setIsServicesModalOpen(false);
      loadData();
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro na associação",
        text: err.message || "Erro ao associar serviços",
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#10b981",
      });
    } finally {
      setSyncingServices(false);
    }
  }

  function toggleServiceSelection(serviceId: string) {
    setSelectedServiceIds((prev) =>
      prev.includes(serviceId)
        ? prev.filter((id) => id !== serviceId)
        : [...prev, serviceId]
    );
  }

  return (
    <div className="max-w-5xl mx-auto space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-white mb-1">Profissionais & Equipe</h1>
          <p className="text-sm text-zinc-400">
            Acompanhe a prontidão, serviços vinculados e horários de trabalho de cada colaborador.
          </p>
        </div>

        {isOwner && (
          <button
            onClick={() => router.push(`/panel/${orgId}/members`)}
            className="px-4 py-2 bg-zinc-800 hover:bg-zinc-700 text-white rounded-lg text-sm font-medium transition-colors border border-zinc-700"
          >
            Gerenciar Membros
          </button>
        )}
      </div>

      {loading ? (
        <div className="p-8 text-center text-zinc-500">Carregando profissionais...</div>
      ) : professionals.length === 0 ? (
        <div className="p-12 text-center rounded-2xl border border-zinc-800 bg-zinc-900/40">
          <p className="text-zinc-400 text-sm mb-2">Nenhum profissional encontrado.</p>
          <p className="text-xs text-zinc-500">
            Adicione membros à organização para habilitá-los como profissionais da agenda.
          </p>
        </div>
      ) : (
        <div className="space-y-4">
          {professionals.map((prof) => {
            const hasPermission = canManage(prof);
            const associatedServices = services.filter((s) => prof.serviceIds.includes(s.id));

            return (
              <div
                key={prof.id}
                className="p-5 rounded-xl border border-zinc-800 bg-zinc-900/50 flex flex-col md:flex-row md:items-center justify-between gap-4"
              >
                <div className="flex items-start gap-4">
                  <div className="w-12 h-12 rounded-full bg-zinc-800 overflow-hidden flex-shrink-0 relative border border-zinc-700">
                    {prof.avatarUrl ? (
                      <Image
                        src={prof.avatarUrl}
                        alt={prof.name}
                        fill
                        className="object-cover"
                      />
                    ) : (
                      <div className="w-full h-full flex items-center justify-center text-zinc-400 text-sm font-semibold">
                        {prof.name.slice(0, 2).toUpperCase()}
                      </div>
                    )}
                  </div>

                  <div>
                    <div className="flex items-center gap-2 mb-1">
                      <h3 className="text-base font-semibold text-white">{prof.name}</h3>
                      <span
                        className={`px-2 py-0.5 rounded-full text-[10px] font-semibold border ${
                          prof.isActive
                            ? "bg-emerald-950 text-emerald-400 border-emerald-800"
                            : "bg-zinc-800 text-zinc-400 border-zinc-700"
                        }`}
                      >
                        {prof.isActive ? "Ativo" : "Inativo"}
                      </span>
                    </div>

                    <p className="text-xs text-zinc-400 mb-2">{prof.email}</p>
                    {prof.bio && (
                      <p className="text-xs text-zinc-300 italic mb-2 line-clamp-2 max-w-xl">
                        &ldquo;{prof.bio}&rdquo;
                      </p>
                    )}

                    <div className="flex flex-wrap items-center gap-1.5 mt-1">
                      <span className="text-[11px] text-zinc-500 mr-1">Serviços:</span>
                      {associatedServices.length === 0 ? (
                        <span className="text-[11px] text-zinc-500 italic">Nenhum serviço</span>
                      ) : (
                        associatedServices.map((s) => (
                          <span
                            key={s.id}
                            className="px-2 py-0.5 bg-zinc-800 border border-zinc-700 rounded text-[11px] text-zinc-300"
                          >
                            {s.name}
                          </span>
                        ))
                      )}
                    </div>
                  </div>
                </div>

                <div className="flex flex-wrap items-center gap-2 self-end md:self-center">
                  <Link
                    href={`/panel/${orgId}/professionals/${prof.id}/schedule`}
                    className="px-3 py-1.5 bg-zinc-800 hover:bg-zinc-700 text-white rounded-lg text-xs font-medium transition-colors border border-zinc-700"
                  >
                    Horários
                  </Link>

                  {hasPermission && (
                    <>
                      <button
                        onClick={() => handleOpenServicesModal(prof)}
                        className="px-3 py-1.5 bg-zinc-800 hover:bg-zinc-700 text-white rounded-lg text-xs font-medium transition-colors border border-zinc-700"
                      >
                        Vincular Serviços
                      </button>

                      <button
                        onClick={() => handleOpenEditModal(prof)}
                        className="px-3 py-1.5 bg-emerald-600 hover:bg-emerald-500 text-white rounded-lg text-xs font-medium transition-colors"
                      >
                        Editar Perfil
                      </button>
                    </>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* Modal Edição Bio & Status */}
      {isEditModalOpen && targetProf && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4">
          <div className="bg-zinc-900 border border-zinc-800 rounded-2xl w-full max-w-md p-6 space-y-4">
            <h2 className="text-lg font-bold text-white">
              Editar Perfil: {targetProf.name}
            </h2>

            <form onSubmit={handleSaveProfessional} className="space-y-4">
              <div>
                <label className="block text-xs font-medium text-zinc-400 mb-1">
                  Biografia / Apresentação
                </label>
                <textarea
                  rows={3}
                  value={bioInput}
                  onChange={(e) => setBioInput(e.target.value)}
                  placeholder="Escreva um breve resumo profissional..."
                  className="w-full bg-zinc-800 border border-zinc-700 rounded-lg px-3 py-2 text-sm text-white placeholder-zinc-500 focus:outline-none focus:border-emerald-500"
                />
              </div>

              <div className="flex items-center gap-2">
                <input
                  type="checkbox"
                  id="isActiveCheck"
                  checked={activeInput}
                  onChange={(e) => setActiveInput(e.target.checked)}
                  className="rounded bg-zinc-800 border-zinc-700 text-emerald-500 focus:ring-emerald-500 cursor-pointer"
                />
                <label
                  htmlFor="isActiveCheck"
                  className="text-xs text-zinc-300 cursor-pointer select-none"
                >
                  Profissional Ativo (exige membro ativo, pelo menos um serviço ativo e horários configurados)
                </label>
              </div>

              <div className="pt-3 border-t border-zinc-800 flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setIsEditModalOpen(false)}
                  disabled={savingProf}
                  className="px-4 py-2 rounded-lg text-sm font-medium text-zinc-400 hover:text-white hover:bg-zinc-800 transition-colors"
                >
                  Cancelar
                </button>
                <button
                  type="submit"
                  disabled={savingProf}
                  className="px-4 py-2 bg-emerald-600 hover:bg-emerald-500 text-white rounded-lg text-sm font-medium transition-colors disabled:opacity-50"
                >
                  {savingProf ? "Salvando..." : "Salvar Alterações"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Modal Associação de Serviços */}
      {isServicesModalOpen && targetProf && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4">
          <div className="bg-zinc-900 border border-zinc-800 rounded-2xl w-full max-w-lg p-6 space-y-4">
            <div>
              <h2 className="text-lg font-bold text-white">Vincular Serviços</h2>
              <p className="text-xs text-zinc-400">
                Selecione os serviços que <strong>{targetProf.name}</strong> está apto(a) a realizar.
              </p>
            </div>

            <form onSubmit={handleSaveServices} className="space-y-4">
              <div className="max-h-60 overflow-y-auto space-y-2 pr-1">
                {services.length === 0 ? (
                  <p className="text-xs text-zinc-500 italic">
                    Nenhum serviço disponível na organização. Crie serviços primeiro.
                  </p>
                ) : (
                  services.map((svc) => (
                    <label
                      key={svc.id}
                      className={`flex items-center justify-between p-3 rounded-lg border cursor-pointer transition-colors ${
                        selectedServiceIds.includes(svc.id)
                          ? "bg-emerald-950/30 border-emerald-800"
                          : "bg-zinc-800/40 border-zinc-700/50 hover:bg-zinc-800"
                      }`}
                    >
                      <div className="flex items-center gap-3">
                        <input
                          type="checkbox"
                          checked={selectedServiceIds.includes(svc.id)}
                          onChange={() => toggleServiceSelection(svc.id)}
                          className="rounded bg-zinc-800 border-zinc-700 text-emerald-500 focus:ring-emerald-500"
                        />
                        <div>
                          <div className="text-sm font-medium text-white">{svc.name}</div>
                          <div className="text-xs text-zinc-400">
                            {formatPriceBRL(svc.priceCents)} • {svc.durationMinutes} min
                          </div>
                        </div>
                      </div>
                      <span
                        className={`text-[10px] px-2 py-0.5 rounded-full font-semibold ${
                          svc.isActive
                            ? "bg-emerald-950 text-emerald-400"
                            : "bg-zinc-800 text-zinc-400"
                        }`}
                      >
                        {svc.isActive ? "Ativo" : "Inativo"}
                      </span>
                    </label>
                  ))
                )}
              </div>

              <div className="pt-3 border-t border-zinc-800 flex justify-end gap-2">
                <button
                  type="button"
                  onClick={() => setIsServicesModalOpen(false)}
                  disabled={syncingServices}
                  className="px-4 py-2 rounded-lg text-sm font-medium text-zinc-400 hover:text-white hover:bg-zinc-800 transition-colors"
                >
                  Cancelar
                </button>
                <button
                  type="submit"
                  disabled={syncingServices}
                  className="px-4 py-2 bg-emerald-600 hover:bg-emerald-500 text-white rounded-lg text-sm font-medium transition-colors disabled:opacity-50"
                >
                  {syncingServices ? "Salvando..." : "Salvar Vínculos"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
