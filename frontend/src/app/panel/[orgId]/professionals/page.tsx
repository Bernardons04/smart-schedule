"use client";

import { useEffect, useState, useMemo } from "react";
import { useParams, useRouter } from "next/navigation";
import Image from "next/image";
import Link from "next/link";
import Swal from "sweetalert2";
import { createClient } from "@/lib/supabase/client";
import {
  Member,
  getOrganization,
  getOrganizationMembers,
  inviteMember,
  deactivateMember,
} from "@/lib/api/organizations";
import { Service, listServices } from "@/lib/api/services";
import {
  Professional,
  UserProfile,
  getCurrentUser,
  listProfessionals,
  updateProfessional,
  syncProfessionalServices,
} from "@/lib/api/professionals";
import {
  Users,
  Clock,
  Briefcase,
  Edit3,
  CheckCircle2,
  XCircle,
  X,
  UserX,
  UserPlus,
} from "lucide-react";

export default function TeamPage() {
  const params = useParams();
  const router = useRouter();
  const orgId = params.orgId as string;

  const [members, setMembers] = useState<Member[]>([]);
  const [professionals, setProfessionals] = useState<Professional[]>([]);
  const [services, setServices] = useState<Service[]>([]);
  const [currentUserProfile, setCurrentUserProfile] = useState<UserProfile | null>(null);
  const [isOwner, setIsOwner] = useState(false);
  const [loading, setLoading] = useState(true);

  // Adicionar colaborador form
  const [emailInput, setEmailInput] = useState("");
  const [inviting, setInviting] = useState(false);

  // Modal de Edição (Bio & Status Profissional)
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

      const [orgData, membersData, profsData, servicesData, userProfile] =
        await Promise.all([
          getOrganization(session.access_token, orgId),
          getOrganizationMembers(session.access_token, orgId),
          listProfessionals(orgId, session.access_token),
          listServices(orgId, session.access_token),
          getCurrentUser(session.access_token),
        ]);

      setIsOwner(orgData.role === "OWNER");
      setMembers(membersData);
      setProfessionals(profsData);
      setServices(servicesData);
      setCurrentUserProfile(userProfile);
    } catch (err: unknown) {
      const message =
        err instanceof Error ? err.message : "Erro ao carregar dados da equipe";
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
    if (orgId) {
      loadData();
    }
  }, [orgId]);

  // Map each member to their corresponding professional entity
  const teamList = useMemo(() => {
    const profMap = new Map<string, Professional>();
    for (const p of professionals) {
      profMap.set(p.userId, p);
    }

    return members.map((m) => ({
      member: m,
      prof: profMap.get(m.userId) || null,
    }));
  }, [members, professionals]);

  // Permissões
  function canManage(member: Member) {
    if (isOwner) return true;
    if (!currentUserProfile) return false;
    return member.userId === currentUserProfile.id;
  }

  // 1. Adicionar colaborador
  async function handleAddMember(e: React.FormEvent) {
    e.preventDefault();
    if (!emailInput.trim()) return;

    setInviting(true);
    try {
      const supabase = createClient();
      const {
        data: { session },
      } = await supabase.auth.getSession();
      if (!session?.access_token) return;

      await inviteMember(session.access_token, orgId, emailInput.trim());
      setEmailInput("");

      Swal.fire({
        icon: "success",
        title: "Colaborador adicionado",
        text: "O colaborador foi vinculado à organização com sucesso.",
        timer: 2000,
        showConfirmButton: false,
      });

      // Recarrega lista completa sincronizada
      const [membersData, profsData] = await Promise.all([
        getOrganizationMembers(session.access_token, orgId),
        listProfessionals(orgId, session.access_token),
      ]);
      setMembers(membersData);
      setProfessionals(profsData);
    } catch (err: unknown) {
      const message =
        err instanceof Error ? err.message : "Erro ao adicionar colaborador";
      Swal.fire({
        icon: "error",
        title: "Erro",
        text: message,
      });
    } finally {
      setInviting(false);
    }
  }

  // 2. Remover colaborador da organização
  async function handleRemoveMember(member: Member) {
    const result = await Swal.fire({
      title: "Remover colaborador?",
      text: `Deseja remover o vínculo de ${member.name || member.email} com a organização? O acesso e a disponibilidade do profissional serão revogados.`,
      icon: "warning",
      showCancelButton: true,
      confirmButtonText: "Sim, remover",
      cancelButtonText: "Cancelar",
      confirmButtonColor: "#ef4444",
    });

    if (!result.isConfirmed) return;

    try {
      const supabase = createClient();
      const {
        data: { session },
      } = await supabase.auth.getSession();
      if (!session?.access_token) return;

      await deactivateMember(session.access_token, orgId, member.userId);

      Swal.fire({
        icon: "success",
        title: "Colaborador removido",
        text: "O colaborador foi removido com sucesso.",
        timer: 2000,
        showConfirmButton: false,
      });

      // Recarrega estado sincronizado
      const [membersData, profsData] = await Promise.all([
        getOrganizationMembers(session.access_token, orgId),
        listProfessionals(orgId, session.access_token),
      ]);
      setMembers(membersData);
      setProfessionals(profsData);
    } catch (err: unknown) {
      const message =
        err instanceof Error ? err.message : "Erro ao remover colaborador";
      Swal.fire({
        icon: "error",
        title: "Erro",
        text: message,
      });
    }
  }

  // 3. Modais de Perfil Profissional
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

  async function handleSaveProf(e: React.FormEvent) {
    e.preventDefault();
    if (!targetProf) return;

    setSavingProf(true);
    try {
      const supabase = createClient();
      const {
        data: { session },
      } = await supabase.auth.getSession();
      if (!session?.access_token) return;

      const updated = await updateProfessional(
        orgId,
        targetProf.id,
        {
          bio: bioInput.trim() || undefined,
          isActive: activeInput,
        },
        session.access_token
      );

      setProfessionals((prev) =>
        prev.map((p) => (p.id === updated.id ? updated : p))
      );
      setIsEditModalOpen(false);

      Swal.fire({
        icon: "success",
        title: "Perfil atualizado",
        timer: 1500,
        showConfirmButton: false,
      });
    } catch (err: unknown) {
      const message =
        err instanceof Error ? err.message : "Erro ao salvar perfil";
      Swal.fire({
        icon: "error",
        title: "Erro",
        text: message,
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

      const updated = await syncProfessionalServices(
        orgId,
        targetProf.id,
        selectedServiceIds,
        session.access_token
      );

      setProfessionals((prev) =>
        prev.map((p) => (p.id === updated.id ? updated : p))
      );
      setIsServicesModalOpen(false);

      Swal.fire({
        icon: "success",
        title: "Serviços vinculados",
        timer: 1500,
        showConfirmButton: false,
      });
    } catch (err: unknown) {
      const message =
        err instanceof Error ? err.message : "Erro ao vincular serviços";
      Swal.fire({
        icon: "error",
        title: "Erro",
        text: message,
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
    <div className="space-y-6 max-w-5xl">
      {/* Cabeçalho */}
      <div>
        <h1 className="text-2xl font-bold text-[var(--ink)] tracking-tight">
          Equipe
        </h1>
        <p className="text-sm text-[var(--muted)] mt-1">
          Gerencie os membros e profissionais da sua organização.
        </p>
      </div>

      {/* Seção 1: Adicionar colaborador (Exclusivo OWNER) */}
      {isOwner && (
        <div className="p-5 rounded-2xl bg-[var(--surface)] border border-[var(--line)] shadow-xs">
          <label className="block text-sm font-semibold text-[var(--ink)] mb-3">
            Adicionar colaborador
          </label>
          <form onSubmit={handleAddMember} className="flex gap-2 max-w">
            <input
              type="email"
              value={emailInput}
              onChange={(e) => setEmailInput(e.target.value)}
              placeholder="E-mail do colaborador"
              required
              className="flex-1 px-4 py-2.5 rounded-xl border border-[var(--line)] bg-[var(--bg)] text-sm text-[var(--ink)] placeholder-[var(--muted)] focus:outline-none focus:ring-2 focus:ring-[var(--brand)] focus:border-transparent transition"
            />
            <button
              type="submit"
              disabled={inviting || !emailInput.trim()}
              className="px-5 py-2.5 rounded-xl bg-[var(--brand)] hover:opacity-90 active:scale-[0.98] text-[var(--bg)] text-sm font-medium transition flex items-center gap-2 shadow-xs disabled:opacity-50 disabled:pointer-events-none shrink-0"
            >
              <UserPlus className="w-4 h-4" />
              {inviting ? "Adicionando..." : "Adicionar"}
            </button>
          </form>
        </div>
      )}

      {/* Seção 2: Lista dos membros da equipe */}
      <div className="space-y-4">
        <div className="flex items-center justify-between">
          <h2 className="text-base font-semibold text-[var(--ink)]">
            Membros da equipe
          </h2>
          <span className="text-xs font-medium px-2.5 py-1 rounded-full bg-[var(--surface)] text-[var(--muted)] border border-[var(--line)]">
            {teamList.length} {teamList.length === 1 ? "membro" : "membros"}
          </span>
        </div>

        {loading ? (
          <div className="p-12 text-center text-sm text-[var(--muted)] bg-[var(--surface)] border border-[var(--line)] rounded-2xl">
            Carregando equipe...
          </div>
        ) : teamList.length === 0 ? (
          <div className="p-12 text-center text-sm text-[var(--muted)] bg-[var(--surface)] border border-[var(--line)] rounded-2xl">
            Nenhum membro encontrado.
          </div>
        ) : (
          <div className="space-y-3">
            {teamList.map(({ member, prof }) => {
              const allowed = canManage(member);
              const isCurrentUser = currentUserProfile?.id === member.userId;
              const initials = member.name
                ? member.name
                    .split(" ")
                    .map((n) => n[0])
                    .slice(0, 2)
                    .join("")
                    .toUpperCase()
                : (member.email || "US").slice(0, 2).toUpperCase();

              return (
                <div
                  key={member.userId}
                  className="p-5 rounded-2xl bg-[var(--surface)] border border-[var(--line)] shadow-xs transition hover:border-[var(--muted)]/40 flex flex-col gap-4"
                >
                  {/* Linha 1: Avatar, Nome, E-mail e Papel */}
                  <div className="flex items-start justify-between gap-4">
                    <div className="flex items-center gap-3.5 min-w-0">
                      <div className="w-11 h-11 rounded-full bg-[var(--bg)] border border-[var(--line)] flex items-center justify-center font-bold text-xs text-[var(--ink)] shrink-0 overflow-hidden relative">
                        {member.avatarUrl ? (
                          <Image
                            src={member.avatarUrl}
                            alt={member.name || member.email}
                            fill
                            className="object-cover"
                          />
                        ) : (
                          <span>{initials}</span>
                        )}
                      </div>
                      <div className="min-w-0">
                        <h3 className="text-sm font-semibold text-[var(--ink)] truncate">
                          {member.name || member.email}
                        </h3>
                        <p className="text-xs text-[var(--muted)] truncate">
                          {member.email}
                        </p>
                      </div>
                    </div>

                    <span
                      className={`text-[11px] font-semibold px-2.5 py-1 rounded-full shrink-0 border ${
                        member.role === "OWNER"
                          ? "bg-purple-500/10 text-purple-600 dark:text-purple-400 border-purple-500/20"
                          : "bg-[var(--bg)] text-[var(--muted)] border-[var(--line)]"
                      }`}
                    >
                      {member.role === "OWNER" ? "Proprietário" : "Colaborador"}
                    </span>
                  </div>

                  {/* Linha 2: Status do Acesso e Status Profissional */}
                  <div className="flex flex-wrap items-center gap-2">
                    {/* Status de Acesso à Organização */}
                    {/* <span
                      className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg text-xs font-medium ${
                        member.isActive
                          ? "bg-[var(--ok)]/10 text-[var(--ok)]"
                          : "bg-[var(--bad)]/10 text-[var(--bad)]"
                      }`}
                    >
                      {member.isActive ? (
                        <>
                          <CheckCircle2 className="w-3.5 h-3.5 shrink-0" />
                          Acesso ativo
                        </>
                      ) : (
                        <>
                          <XCircle className="w-3.5 h-3.5 shrink-0" />
                          Acesso inativo
                        </>
                      )}
                    </span> */}

                    {/* Status do Perfil Profissional */}
                    {prof && (
                      <span
                        className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-lg text-xs font-medium ${
                          prof.isActive
                            ? "bg-[var(--ok)]/10 text-[var(--ok)]"
                            : "bg-amber-500/10 text-amber-600 dark:text-amber-400"
                        }`}
                      >
                        {prof.isActive ? (
                          <>
                            <CheckCircle2 className="w-3.5 h-3.5 shrink-0" />
                            Profissional ativo
                          </>
                        ) : (
                          <>
                            <XCircle className="w-3.5 h-3.5 shrink-0" />
                            Profissional inativo
                          </>
                        )}
                      </span>
                    )}
                  </div>

                  {/* Linha 3: Botões de Ação */}
                  <div className="flex flex-wrap items-center justify-between gap-3 pt-1 border-t border-[var(--line)]/60">
                    <div className="flex items-center gap-2">
                      {prof ? (
                        <>
                          <Link
                            href={
                              allowed
                                ? `/panel/${orgId}/professionals/${prof.id}/schedule`
                                : "#"
                            }
                            className={`px-3 py-1.5 rounded-xl border border-[var(--line)] bg-[var(--bg)] text-xs font-medium text-[var(--ink)] hover:bg-[var(--line)]/30 transition flex items-center gap-1.5 ${
                              !allowed ? "opacity-50 pointer-events-none" : ""
                            }`}
                          >
                            <Clock className="w-3.5 h-3.5 text-[var(--muted)]" />
                            Horários
                          </Link>

                          <button
                            type="button"
                            onClick={() => handleOpenServicesModal(prof)}
                            disabled={!allowed}
                            className="px-3 py-1.5 rounded-xl border border-[var(--line)] bg-[var(--bg)] text-xs font-medium text-[var(--ink)] hover:bg-[var(--line)]/30 transition flex items-center gap-1.5 disabled:opacity-50 disabled:pointer-events-none"
                          >
                            <Briefcase className="w-3.5 h-3.5 text-[var(--muted)]" />
                            Serviços
                          </button>

                          <button
                            type="button"
                            onClick={() => handleOpenEditModal(prof)}
                            disabled={!allowed}
                            className="px-3 py-1.5 rounded-xl border border-[var(--line)] bg-[var(--bg)] text-xs font-medium text-[var(--ink)] hover:bg-[var(--line)]/30 transition flex items-center gap-1.5 disabled:opacity-50 disabled:pointer-events-none"
                          >
                            <Edit3 className="w-3.5 h-3.5 text-[var(--muted)]" />
                            Editar
                          </button>
                        </>
                      ) : (
                        <span className="text-xs text-[var(--muted)] italic">
                          Perfil profissional não configurado
                        </span>
                      )}
                    </div>

                    {/* Botão Remover colaborador (Apenas OWNER, não pode remover a si mesmo) */}
                    {isOwner && !isCurrentUser && member.isActive && (
                      <button
                        type="button"
                        onClick={() => handleRemoveMember(member)}
                        className="text-xs font-medium text-[var(--bad)] hover:underline transition flex items-center gap-1.5 ml-auto py-1"
                      >
                        <UserX className="w-3.5 h-3.5" />
                        Remover colaborador
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* MODAL 1: Editar Perfil Profissional (Bio e Status) */}
      {isEditModalOpen && targetProf && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/40 backdrop-blur-xs">
          <div className="bg-[var(--surface)] border border-[var(--line)] rounded-2xl max-w-md w-full p-6 shadow-xl animate-in fade-in zoom-in-95 duration-150">
            <div className="flex items-center justify-between pb-4 border-b border-[var(--line)]">
              <div>
                <h3 className="text-lg font-bold text-[var(--ink)]">
                  Editar Perfil
                </h3>
                <p className="text-xs text-[var(--muted)] mt-0.5">
                  {targetProf.name}
                </p>
              </div>
              <button
                type="button"
                onClick={() => setIsEditModalOpen(false)}
                className="text-[var(--muted)] hover:text-[var(--ink)] p-1 rounded-lg transition"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <form onSubmit={handleSaveProf} className="space-y-4 pt-4">
              <div>
                <label className="block text-xs font-medium text-[var(--muted)] mb-1.5">
                  Biografia / Apresentação
                </label>
                <textarea
                  rows={3}
                  value={bioInput}
                  onChange={(e) => setBioInput(e.target.value)}
                  placeholder="Ex: Especialista em degradê e visagismo..."
                  className="w-full px-3.5 py-2.5 rounded-xl border border-[var(--line)] bg-[var(--bg)] text-sm text-[var(--ink)] placeholder-[var(--muted)] focus:outline-none focus:ring-2 focus:ring-[var(--brand)] transition"
                />
              </div>

              <div className="p-3.5 rounded-xl bg-[var(--bg)] border border-[var(--line)] flex items-center justify-between">
                <div>
                  <span className="text-xs font-semibold text-[var(--ink)] block">
                    Disponível para agendamento
                  </span>
                  <span className="text-[11px] text-[var(--muted)]">
                    Exige membro ativo, serviços e horários cadastrados.
                  </span>
                </div>
                <input
                  type="checkbox"
                  checked={activeInput}
                  onChange={(e) => setActiveInput(e.target.checked)}
                  className="w-4 h-4 rounded text-[var(--brand)] focus:ring-[var(--brand)] border-[var(--line)] cursor-pointer"
                />
              </div>

              <div className="flex items-center justify-end gap-2 pt-2">
                <button
                  type="button"
                  onClick={() => setIsEditModalOpen(false)}
                  className="px-4 py-2 rounded-xl border border-[var(--line)] text-xs font-medium text-[var(--ink)] hover:bg-[var(--line)]/30 transition"
                >
                  Cancelar
                </button>
                <button
                  type="submit"
                  disabled={savingProf}
                  className="px-4 py-2 rounded-xl bg-[var(--brand)] text-[var(--bg)] text-xs font-medium hover:opacity-90 transition disabled:opacity-50"
                >
                  {savingProf ? "Salvando..." : "Salvar Alterações"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* MODAL 2: Vincular Serviços ao Profissional */}
      {isServicesModalOpen && targetProf && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/40 backdrop-blur-xs">
          <div className="bg-[var(--surface)] border border-[var(--line)] rounded-2xl max-w-lg w-full p-6 shadow-xl animate-in fade-in zoom-in-95 duration-150">
            <div className="flex items-center justify-between pb-4 border-b border-[var(--line)]">
              <div>
                <h3 className="text-lg font-bold text-[var(--ink)]">
                  Vincular Serviços
                </h3>
                <p className="text-xs text-[var(--muted)] mt-0.5">
                  Selecione quais serviços {targetProf.name} realiza
                </p>
              </div>
              <button
                type="button"
                onClick={() => setIsServicesModalOpen(false)}
                className="text-[var(--muted)] hover:text-[var(--ink)] p-1 rounded-lg transition"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <form onSubmit={handleSaveServices} className="space-y-4 pt-4">
              <div className="max-h-64 overflow-y-auto space-y-2 pr-1">
                {services.length === 0 ? (
                  <p className="text-xs text-[var(--muted)] italic text-center py-4">
                    Nenhum serviço cadastrado na organização.
                  </p>
                ) : (
                  services.map((svc) => {
                    const isSelected = selectedServiceIds.includes(svc.id);
                    return (
                      <div
                        key={svc.id}
                        onClick={() => toggleServiceSelection(svc.id)}
                        className={`p-3 rounded-xl border cursor-pointer flex items-center justify-between transition ${
                          isSelected
                            ? "bg-[var(--brand)]/10 border-[var(--brand)]"
                            : "bg-[var(--bg)] border-[var(--line)] hover:border-[var(--muted)]"
                        }`}
                      >
                        <div>
                          <span className="text-xs font-semibold text-[var(--ink)] block">
                            {svc.name}
                          </span>
                          <span className="text-[11px] text-[var(--muted)]">
                            {svc.durationMinutes} min • R${" "}
                            {(svc.priceCents / 100).toFixed(2).replace(".", ",")}
                          </span>
                        </div>
                        <input
                          type="checkbox"
                          checked={isSelected}
                          onChange={() => {}} // tratado no wrapper div
                          className="w-4 h-4 rounded text-[var(--brand)] focus:ring-[var(--brand)] border-[var(--line)] pointer-events-none"
                        />
                      </div>
                    );
                  })
                )}
              </div>

              <div className="flex items-center justify-end gap-2 pt-2 border-t border-[var(--line)]">
                <button
                  type="button"
                  onClick={() => setIsServicesModalOpen(false)}
                  className="px-4 py-2 rounded-xl border border-[var(--line)] text-xs font-medium text-[var(--ink)] hover:bg-[var(--line)]/30 transition"
                >
                  Cancelar
                </button>
                <button
                  type="submit"
                  disabled={syncingServices}
                  className="px-4 py-2 rounded-xl bg-[var(--brand)] text-[var(--bg)] text-xs font-medium hover:opacity-90 transition disabled:opacity-50"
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
