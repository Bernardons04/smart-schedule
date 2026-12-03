"use client";

import { useEffect, useState } from "react";
import { useParams } from "next/navigation";
import Link from "next/link";
import { createClient } from "@/lib/supabase/client";
import { getOrganization, Organization } from "@/lib/api/organizations";
import { listProfessionals, Professional } from "@/lib/api/professionals";
import { listServices, Service } from "@/lib/api/services";
import {
  Calendar,
  Users,
  Scissors,
  ExternalLink,
  ArrowRight,
  Clock,
  Phone,
  MapPin,
  BarChart2,
} from "lucide-react";

export default function OrgOverviewPage() {
  const params = useParams();
  const orgId = params?.orgId as string;

  const [org, setOrg] = useState<Organization | null>(null);
  const [professionals, setProfessionals] = useState<Professional[]>([]);
  const [services, setServices] = useState<Service[]>([]);
  const [isOwner, setIsOwner] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    async function init() {
      const supabase = createClient();
      const {
        data: { session },
      } = await supabase.auth.getSession();

      if (!session?.access_token) {
        setLoading(false);
        return;
      }

      try {
        const [orgData, profsData, servicesData] = await Promise.all([
          getOrganization(session.access_token, orgId),
          listProfessionals(orgId, session.access_token),
          listServices(orgId, session.access_token),
        ]);

        setOrg(orgData);
        setIsOwner(orgData.role === "OWNER");
        setProfessionals(profsData || []);
        setServices(servicesData || []);
      } catch (err: unknown) {
        setError(err instanceof Error ? err.message : "Erro ao carregar dados da organização.");
      } finally {
        setLoading(false);
      }
    }

    if (orgId) {
      init();
    }
  }, [orgId]);

  if (loading) {
    return (
      <div className="max-w-6xl mx-auto py-12 flex items-center justify-center text-[var(--muted)] text-xs">
        <span className="w-2 h-2 rounded-full bg-[var(--brand)] animate-ping mr-2" />
        Carregando visão geral...
      </div>
    );
  }

  return (
    <div className="max-w-6xl mx-auto space-y-6">
      {/* 1. Header with Organization Info */}
      <div className="p-6 rounded-[10px] border border-[var(--line)] bg-[var(--surface)]">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl font-bold text-[var(--ink)] mb-1">
              {org?.name || "Organização"}
            </h1>
            <p className="text-sm text-[var(--muted)] flex items-center gap-2">
              <span>Página pública:</span>
              <a
                href={`/schedule/${org?.slug || ""}`}
                target="_blank"
                rel="noopener noreferrer"
                className="font-mono text-[var(--brand)] hover:underline inline-flex items-center gap-1 font-semibold"
              >
                /schedule/{org?.slug || "..."}
                <ExternalLink size={12} strokeWidth={1.8} />
              </a>
            </p>
          </div>
          <span className="self-start sm:self-auto px-3 py-1 rounded-full text-xs font-semibold bg-[var(--brand-soft)] text-[var(--brand)] border border-[var(--line)]">
            {isOwner ? "Proprietário" : "Colaborador"}
          </span>
        </div>
      </div>

      {error && (
        <div className="p-4 rounded-[10px] border border-rose-500/30 bg-rose-500/10 text-rose-500 text-xs">
          {error}
        </div>
      )}

      {/* 2. Quick Access Cards */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        <Link
          href={`/panel/${orgId}/bookings`}
          className="p-5 rounded-[10px] border border-[var(--line)] bg-[var(--surface)] hover:border-[var(--brand)] transition group flex items-start justify-between"
        >
          <div className="space-y-1">
            <div className="w-10 h-10 rounded-lg bg-[var(--brand-soft)] text-[var(--brand)] flex items-center justify-center mb-3">
              <Calendar size={20} strokeWidth={1.8} />
            </div>
            <h2 className="text-base font-semibold text-[var(--ink)] group-hover:text-[var(--brand)] transition-colors">
              Agenda & Agendamentos
            </h2>
            <p className="text-xs text-[var(--muted)]">
              Controle a presença, status e horários em calendário ou tabela.
            </p>
          </div>
          <ArrowRight size={18} strokeWidth={1.8} className="text-[var(--muted)] group-hover:text-[var(--brand)] transition" />
        </Link>

        <Link
          href={`/panel/${orgId}/dashboard`}
          className="p-5 rounded-[10px] border border-[var(--line)] bg-[var(--surface)] hover:border-[var(--brand)] transition group flex items-start justify-between"
        >
          <div className="space-y-1">
            <div className="w-10 h-10 rounded-lg bg-[var(--brand-soft)] text-[var(--brand)] flex items-center justify-center mb-3">
              <BarChart2 size={20} strokeWidth={1.8} />
            </div>
            <h2 className="text-base font-semibold text-[var(--ink)] group-hover:text-[var(--brand)] transition-colors">
              Métricas & Faturamento
            </h2>
            <p className="text-xs text-[var(--muted)]">
              KPIs de faturamento, serviços mais procurados e evolução diária.
            </p>
          </div>
          <ArrowRight size={18} strokeWidth={1.8} className="text-[var(--muted)] group-hover:text-[var(--brand)] transition" />
        </Link>

        <Link
          href={`/panel/${orgId}/services`}
          className="p-5 rounded-[10px] border border-[var(--line)] bg-[var(--surface)] hover:border-[var(--brand)] transition group flex items-start justify-between"
        >
          <div className="space-y-1">
            <div className="w-10 h-10 rounded-lg bg-[var(--brand-soft)] text-[var(--brand)] flex items-center justify-center mb-3">
              <Scissors size={20} strokeWidth={1.8} />
            </div>
            <h2 className="text-base font-semibold text-[var(--ink)] group-hover:text-[var(--brand)] transition-colors">
              Serviços Cadastrados
            </h2>
            <p className="text-xs text-[var(--muted)]">
              {services.length} {services.length === 1 ? "serviço disponível" : "serviços disponíveis"}.
            </p>
          </div>
          <ArrowRight size={18} strokeWidth={1.8} className="text-[var(--muted)] group-hover:text-[var(--brand)] transition" />
        </Link>
      </div>

      {/* 3. Team Summary */}
      <div className="p-6 rounded-[10px] border border-[var(--line)] bg-[var(--surface)] space-y-4">
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Users size={18} strokeWidth={1.8} className="text-[var(--brand)]" />
            <h2 className="text-base font-bold text-[var(--ink)]">Equipe & Profissionais</h2>
          </div>
          <Link
            href={`/panel/${orgId}/professionals`}
            className="text-xs font-semibold text-[var(--brand)] hover:underline flex items-center gap-1"
          >
            Ver todos ({professionals.length})
            <ArrowRight size={14} strokeWidth={1.8} />
          </Link>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 gap-3">
          {professionals.slice(0, 6).map((prof) => (
            <Link
              key={prof.id}
              href={`/panel/${orgId}/professionals/${prof.id}/schedule`}
              className="p-3.5 rounded-lg border border-[var(--line)] bg-[var(--bg)] hover:border-[var(--brand)] transition flex items-center justify-between"
            >
              <div className="min-w-0">
                <p className="text-xs font-semibold text-[var(--ink)] truncate">{prof.name}</p>
                <p className="text-[11px] text-[var(--muted)] truncate">{prof.email}</p>
              </div>
              <span className={`px-2 py-0.5 rounded text-[10px] font-medium shrink-0 ml-2 ${
                prof.isActive ? "bg-emerald-100 text-emerald-800" : "bg-zinc-200 text-zinc-600"
              }`}>
                {prof.isActive ? "Ativo" : "Inativo"}
              </span>
            </Link>
          ))}
        </div>
      </div>

      {/* 4. Compact Organization Settings Info */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        <div className="p-4 rounded-[10px] border border-[var(--line)] bg-[var(--surface)]">
          <span className="text-[11px] font-semibold text-[var(--muted)] uppercase tracking-wider flex items-center gap-1.5 mb-1">
            <Clock size={13} strokeWidth={1.8} />
            Cancelamento pelo Cliente
          </span>
          <p className="text-sm font-semibold text-[var(--ink)]">
            Mínimo de {org?.cancellationNoticeHours ?? 2}h de antecedência
          </p>
        </div>

        <div className="p-4 rounded-[10px] border border-[var(--line)] bg-[var(--surface)]">
          <span className="text-[11px] font-semibold text-[var(--muted)] uppercase tracking-wider flex items-center gap-1.5 mb-1">
            <Phone size={13} strokeWidth={1.8} />
            Telefone Público
          </span>
          <p className="text-sm font-semibold text-[var(--ink)]">
            {org?.contactPhone || "Não configurado"}
          </p>
        </div>

        <div className="p-4 rounded-[10px] border border-[var(--line)] bg-[var(--surface)]">
          <span className="text-[11px] font-semibold text-[var(--muted)] uppercase tracking-wider flex items-center gap-1.5 mb-1">
            <MapPin size={13} strokeWidth={1.8} />
            Endereço
          </span>
          <p className="text-sm font-semibold text-[var(--ink)] truncate">
            {org?.addressText || "Não informado"}
          </p>
        </div>
      </div>
    </div>
  );
}
