"use client";

import React from "react";
import {
  AreaChart,
  Area,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ResponsiveContainer,
} from "recharts";
import { DailyTimelinePoint } from "@/lib/api/metrics";

export interface RevenueTimelineChartProps {
  data: DailyTimelinePoint[];
}

export function RevenueTimelineChart({ data }: RevenueTimelineChartProps) {
  function formatMoney(cents: number) {
    return new Intl.NumberFormat("pt-BR", {
      style: "currency",
      currency: "BRL",
    }).format(cents / 100);
  }

  function formatDateLabel(dateStr: string) {
    if (!dateStr) return "";
    const parts = dateStr.split("-");
    if (parts.length === 3) {
      return `${parts[2]}/${parts[1]}`;
    }
    return dateStr;
  }

  const chartData = data.map((d) => ({
    ...d,
    formattedDate: formatDateLabel(d.date),
    revenueReais: d.revenueCents / 100,
  }));

  const hasAnyRevenue = data.some((d) => d.revenueCents > 0 || d.completedCount > 0);

  return (
    <div className="p-6 rounded-2xl border border-zinc-800 bg-zinc-900/40 space-y-4">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-1">
        <div>
          <h2 className="text-base font-bold text-white">Evolução de Faturamento</h2>
          <p className="text-xs text-zinc-400 mt-0.5">
            Receita diária realizada com serviços concluídos
          </p>
        </div>
      </div>

      {!hasAnyRevenue ? (
        <div className="h-64 flex flex-col items-center justify-center text-center p-6 border border-dashed border-zinc-800 rounded-xl">
          <span className="text-2xl mb-2">📊</span>
          <p className="text-sm font-medium text-zinc-400">Nenhum atendimento realizado no período</p>
          <p className="text-xs text-zinc-600 mt-1">
            Conclua agendamentos no calendário para visualizar a evolução de faturamento.
          </p>
        </div>
      ) : (
        <div className="h-64 w-full">
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart data={chartData} margin={{ top: 10, right: 10, left: 0, bottom: 0 }}>
              <defs>
                <linearGradient id="revenueGradient" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="5%" stopColor="#10b981" stopOpacity={0.35} />
                  <stop offset="95%" stopColor="#10b981" stopOpacity={0.0} />
                </linearGradient>
              </defs>
              <CartesianGrid strokeDasharray="3 3" stroke="#27272a" vertical={false} />
              <XAxis
                dataKey="formattedDate"
                stroke="#71717a"
                fontSize={11}
                tickLine={false}
                axisLine={false}
              />
              <YAxis
                stroke="#71717a"
                fontSize={11}
                tickLine={false}
                axisLine={false}
                tickFormatter={(val) => `R$${val}`}
              />
              <Tooltip
                content={({ active, payload }) => {
                  if (active && payload && payload.length) {
                    const item = payload[0].payload as DailyTimelinePoint & { formattedDate: string };
                    return (
                      <div className="bg-zinc-950 border border-zinc-800 rounded-xl p-3 shadow-xl text-xs space-y-1">
                        <p className="font-semibold text-white">{item.formattedDate}</p>
                        <p className="text-emerald-400 font-bold">{formatMoney(item.revenueCents)}</p>
                        <p className="text-zinc-400">{item.completedCount} serviço(s) concluído(s)</p>
                      </div>
                    );
                  }
                  return null;
                }}
              />
              <Area
                type="monotone"
                dataKey="revenueReais"
                stroke="#10b981"
                strokeWidth={2}
                fillOpacity={1}
                fill="url(#revenueGradient)"
              />
            </AreaChart>
          </ResponsiveContainer>
        </div>
      )}
    </div>
  );
}
