"use client";

import { useEffect, useState, useCallback } from "react";
import { useParams } from "next/navigation";
import { createClient } from "@/lib/supabase/client";
import { getOrganization, Organization } from "@/lib/api/organizations";
import { listProfessionals, Professional } from "@/lib/api/professionals";
import {
  getOrganizationMetrics,
  MetricPeriod,
  OrganizationMetricsResponse,
} from "@/lib/api/metrics";
import { MetricsKpiCards } from "@/components/panel/metrics/MetricsKpiCards";
import { RevenueTimelineChart } from "@/components/panel/metrics/RevenueTimelineChart";
import { TopServicesChart } from "@/components/panel/metrics/TopServicesChart";
import { StatusDistributionChart } from "@/components/panel/metrics/StatusDistributionChart";

export default function OrgDashboardPage() {
  const params = useParams();
  const orgId = params?.orgId as string;

  const [token, setToken] = useState<string | null>(null);
  const [org, setOrg] = useState<Organization | null>(null);
  const [professionals, setProfessionals] = useState<Professional[]>([]);
  const [isOwner, setIsOwner] = useState(false);

  // Filter states
  const [period, setPeriod] = useState<MetricPeriod>("30d");
  const [selectedProfId, setSelectedProfId] = useState<string>("");

  // Metrics state
  const [metrics, setMetrics] = useState<OrganizationMetricsResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [metricsLoading, setMetricsLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // Initialize session and organization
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

      setToken(session.access_token);

      try {
        const [orgData, profsData] = await Promise.all([
          getOrganization(session.access_token, orgId),
          listProfessionals(orgId, session.access_token),
        ]);

        setOrg(orgData);
        setIsOwner(orgData.role === "OWNER");
        setProfessionals(profsData || []);
      } catch (err: unknown) {
        setError(err instanceof Error ? err.message : "Erro ao carregar organização.");
      } finally {
        setLoading(false);
      }
    }

    if (orgId) {
      init();
    }
  }, [orgId]);

  // Load metrics when token, period or selectedProfId changes
  const fetchMetrics = useCallback(async () => {
    if (!token || !orgId) return;

    setMetricsLoading(true);
    try {
      const data = await getOrganizationMetrics(token, orgId, {
        period,
        professionalId: isOwner && selectedProfId ? selectedProfId : undefined,
      });
      setMetrics(data);
      setError(null);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Erro ao carregar métricas.");
    } finally {
      setMetricsLoading(false);
    }
  }, [token, orgId, period, selectedProfId, isOwner]);

  useEffect(() => {
    if (token) {
      fetchMetrics();
    }
  }, [token, fetchMetrics]);

  if (loading) {
    return (
      <div className="max-w-6xl mx-auto py-12 flex items-center justify-center text-zinc-500 text-xs">
        <span className="w-2 h-2 rounded-full bg-blue-500 animate-ping mr-2" />
        Carregando painel de métricas...
      </div>
    );
  }

  return (
    <div className="max-w-6xl mx-auto space-y-6">
      {/* 1. Header with Title & Public Link */}
      <div className="p-6 rounded-2xl border border-zinc-800 bg-zinc-900/40">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl font-bold text-white mb-1">
              {org?.name || "Organização"}
            </h1>
            <p className="text-sm text-zinc-400">
              Link público para agendamentos:{" "}
              <a
                href={`/empresa/${org?.slug || ""}`}
                target="_blank"
                rel="noopener noreferrer"
                className="font-mono text-emerald-400 hover:underline"
              >
                /empresa/{org?.slug || "..."}
              </a>
            </p>
          </div>
          <span className="self-start sm:self-auto px-3 py-1 rounded-full text-xs font-semibold bg-emerald-950 text-emerald-400 border border-emerald-800">
            {isOwner ? "Proprietário" : "Colaborador"}
          </span>
        </div>
      </div>

      {/* 2. Controls Bar: Period Switcher & Professional Filter */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 bg-zinc-900/60 border border-zinc-800/80 p-3 rounded-2xl">
        {/* Period Selector Tabs */}
        <div className="flex items-center gap-1 bg-zinc-950 p-1 rounded-xl border border-zinc-800">
          <button
            type="button"
            onClick={() => setPeriod("7d")}
            className={`px-3 py-1.5 rounded-lg text-xs font-medium transition ${
              period === "7d"
                ? "bg-zinc-800 text-white shadow-xs"
                : "text-zinc-400 hover:text-zinc-200"
            }`}
          >
            Últimos 7 dias
          </button>
          <button
            type="button"
            onClick={() => setPeriod("30d")}
            className={`px-3 py-1.5 rounded-lg text-xs font-medium transition ${
              period === "30d"
                ? "bg-zinc-800 text-white shadow-xs"
                : "text-zinc-400 hover:text-zinc-200"
            }`}
          >
            Últimos 30 dias
          </button>
          <button
            type="button"
            onClick={() => setPeriod("month")}
            className={`px-3 py-1.5 rounded-lg text-xs font-medium transition ${
              period === "month"
                ? "bg-zinc-800 text-white shadow-xs"
                : "text-zinc-400 hover:text-zinc-200"
            }`}
          >
            Mês atual
          </button>
        </div>

        {/* Professional Filter (OWNER only) */}
        {isOwner && professionals.length > 0 && (
          <div className="flex items-center gap-2">
            <label htmlFor="profFilter" className="text-xs text-zinc-400 whitespace-nowrap">
              Profissional:
            </label>
            <select
              id="profFilter"
              value={selectedProfId}
              onChange={(e) => setSelectedProfId(e.target.value)}
              className="bg-zinc-950 border border-zinc-800 rounded-xl px-3 py-1.5 text-xs text-white focus:outline-hidden focus:ring-1 focus:ring-emerald-500"
            >
              <option value="">Todos os profissionais</option>
              {professionals.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name} {!p.isActive ? "(Inativo)" : ""}
                </option>
              ))}
            </select>
          </div>
        )}
      </div>

      {/* 3. Error Banner */}
      {error && (
        <div className="p-4 rounded-xl border border-rose-500/30 bg-rose-500/10 text-rose-400 text-xs">
          {error}
        </div>
      )}

      {/* 4. Loading indicator or Dashboard Content */}
      {metricsLoading && !metrics ? (
        <div className="py-12 flex items-center justify-center text-zinc-500 text-xs">
          <span className="w-2 h-2 rounded-full bg-emerald-500 animate-ping mr-2" />
          Atualizando indicadores analíticos...
        </div>
      ) : metrics ? (
        <div className="space-y-6">
          {/* KPI Cards */}
          <MetricsKpiCards
            operational={metrics.operational}
            period={metrics.period}
          />

          {/* Revenue Timeline */}
          <RevenueTimelineChart data={metrics.period.dailyTimeline} />

          {/* Side by Side: Top Services & Status Distribution */}
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            <TopServicesChart data={metrics.period.topServices} />
            <StatusDistributionChart data={metrics.period.statusDistribution} />
          </div>
        </div>
      ) : null}

      {/* 5. Compact Organization Metadata Info Footer */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-4 pt-4 border-t border-zinc-900">
        <div className="p-4 rounded-xl border border-zinc-800/60 bg-zinc-900/20">
          <span className="text-[10px] font-semibold text-zinc-500 uppercase tracking-wider block">
            Cancelamento pelo Cliente
          </span>
          <p className="text-sm font-medium text-zinc-200 mt-1">
            Mínimo de {org?.cancellationNoticeHours ?? 2}h de antecedência
          </p>
        </div>

        <div className="p-4 rounded-xl border border-zinc-800/60 bg-zinc-900/20">
          <span className="text-[10px] font-semibold text-zinc-500 uppercase tracking-wider block">
            Telefone Público
          </span>
          <p className="text-sm font-medium text-zinc-200 mt-1">
            {org?.contactPhone || "Não configurado"}
          </p>
        </div>

        <div className="p-4 rounded-xl border border-zinc-800/60 bg-zinc-900/20">
          <span className="text-[10px] font-semibold text-zinc-500 uppercase tracking-wider block">
            Endereço
          </span>
          <p className="text-sm font-medium text-zinc-200 mt-1 line-clamp-1">
            {org?.addressText || "Não informado"}
          </p>
        </div>
      </div>
    </div>
  );
}
