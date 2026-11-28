import React from "react";
import { OperationalMetrics, PeriodMetrics } from "@/lib/api/metrics";

export interface MetricsKpiCardsProps {
  operational: OperationalMetrics;
  period: PeriodMetrics;
}

export function MetricsKpiCards({ operational, period }: MetricsKpiCardsProps) {
  function formatMoney(cents: number) {
    return new Intl.NumberFormat("pt-BR", {
      style: "currency",
      currency: "BRL",
    }).format(cents / 100);
  }

  return (
    <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
      {/* 1. Receita Estimada */}
      <div className="p-5 rounded-[10px] border border-[var(--line)] bg-[var(--surface)] relative overflow-hidden">
        <div className="flex items-center justify-between">
          <span className="text-xs font-medium text-[var(--muted)] uppercase tracking-wider">
            Receita Realizada
          </span>
          <span className="w-8 h-8 rounded-lg bg-emerald-500/10 text-[var(--ok)] flex items-center justify-center text-sm font-semibold">
            R$
          </span>
        </div>
        <div className="mt-3">
          <p className="text-2xl font-bold tracking-tight text-[var(--ink)]">
            {formatMoney(period.totalRevenueCents)}
          </p>
          <p className="text-xs text-[var(--muted)] mt-1">
            {period.completedCount} serviço(s) concluído(s) no período
          </p>
        </div>
      </div>

      {/* 2. Total de Atendimentos Concluídos & Ticket Médio */}
      <div className="p-5 rounded-[10px] border border-[var(--line)] bg-[var(--surface)] relative overflow-hidden">
        <div className="flex items-center justify-between">
          <span className="text-xs font-medium text-[var(--muted)] uppercase tracking-wider">
            Ticket Médio
          </span>
          <span className="w-8 h-8 rounded-lg bg-blue-500/10 text-blue-400 flex items-center justify-center text-sm">
            🎯
          </span>
        </div>
        <div className="mt-3">
          <p className="text-2xl font-bold tracking-tight text-[var(--ink)]">
            {formatMoney(period.averageTicketCents)}
          </p>
          <p className="text-xs text-[var(--muted)] mt-1">
            Média por atendimento concluído
          </p>
        </div>
      </div>

      {/* 3. Taxas: Não Comparecimento & Cancelamento */}
      <div className="p-5 rounded-[10px] border border-[var(--line)] bg-[var(--surface)] relative overflow-hidden">
        <div className="flex items-center justify-between">
          <span className="text-xs font-medium text-[var(--muted)] uppercase tracking-wider">
            Taxa de No-Show
          </span>
          <span className="w-8 h-8 rounded-lg bg-amber-500/10 text-amber-400 flex items-center justify-center text-sm">
            ⚠️
          </span>
        </div>
        <div className="mt-3">
          <p className="text-2xl font-bold tracking-tight text-amber-300">
            {period.noShowRate.toFixed(1)}%
          </p>
          <p className="text-xs text-[var(--muted)] mt-1">
            Cancelamentos: {period.cancellationRate.toFixed(1)}% dos resolvidos
          </p>
        </div>
      </div>

      {/* 4. Pendentes de Finalização (Live Operational Gauge) */}
      <div className={`p-5 rounded-[10px] border relative overflow-hidden ${
        operational.pendingCompletionCount > 0
          ? "border-amber-500/30 bg-amber-500/5"
          : "border-[var(--line)] bg-[var(--surface)]"
      }`}>
        <div className="flex items-center justify-between">
          <span className="text-xs font-medium text-[var(--muted)] uppercase tracking-wider">
            Pendentes
          </span>
          <span className="w-8 h-8 rounded-lg bg-amber-500/10 text-amber-300 flex items-center justify-center text-sm">
            ⏳
          </span>
        </div>
        <div className="mt-3">
          <div className="flex items-center gap-2">
            <p className={`text-2xl font-bold tracking-tight ${
              operational.pendingCompletionCount > 0 ? "text-amber-300" : "text-[var(--ink)]"
            }`}>
              {operational.pendingCompletionCount}
            </p>
            {operational.pendingCompletionCount > 0 && (
              <span className="px-1.5 py-0.5 rounded text-[10px] font-medium bg-amber-500/20 text-amber-300 border border-amber-500/40">
                Ação necessária
              </span>
            )}
          </div>
          <p className="text-xs text-[var(--muted)] mt-1">
            Horários passados aguardando baixa
          </p>
        </div>
      </div>
    </div>
  );
}

