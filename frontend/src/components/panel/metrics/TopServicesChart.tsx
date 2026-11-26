"use client";

import React from "react";
import {
  BarChart,
  Bar,
  XAxis,
  YAxis,
  Tooltip,
  ResponsiveContainer,
  Cell,
} from "recharts";
import { TopServiceMetric } from "@/lib/api/metrics";

export interface TopServicesChartProps {
  data: TopServiceMetric[];
}

const BAR_COLORS = ["#10b981", "#3b82f6", "#8b5cf6", "#ec4899", "#f59e0b"];

export function TopServicesChart({ data }: TopServicesChartProps) {
  function formatMoney(cents: number) {
    return new Intl.NumberFormat("pt-BR", {
      style: "currency",
      currency: "BRL",
    }).format(cents / 100);
  }

  const hasData = data && data.length > 0;

  return (
    <div className="p-6 rounded-2xl border border-zinc-800 bg-zinc-900/40 space-y-4">
      <div>
        <h2 className="text-base font-bold text-white">Serviços Mais Realizados</h2>
        <p className="text-xs text-zinc-400 mt-0.5">
          Ranking exclusivo de atendimentos concluídos (COMPLETED) no período
        </p>
      </div>

      {!hasData ? (
        <div className="h-64 flex flex-col items-center justify-center text-center p-6 border border-dashed border-zinc-800 rounded-xl">
          <span className="text-2xl mb-2">✂️</span>
          <p className="text-sm font-medium text-zinc-400">Nenhum serviço realizado ainda</p>
          <p className="text-xs text-zinc-600 mt-1">
            Os serviços finalizados com sucesso aparecerão no ranking.
          </p>
        </div>
      ) : (
        <div className="h-64 w-full">
          <ResponsiveContainer width="100%" height="100%">
            <BarChart
              layout="vertical"
              data={data}
              margin={{ top: 5, right: 20, left: 20, bottom: 5 }}
            >
              <XAxis type="number" stroke="#71717a" fontSize={11} tickLine={false} axisLine={false} />
              <YAxis
                type="category"
                dataKey="serviceName"
                stroke="#71717a"
                fontSize={11}
                tickLine={false}
                axisLine={false}
                width={110}
              />
              <Tooltip
                content={({ active, payload }) => {
                  if (active && payload && payload.length) {
                    const item = payload[0].payload as TopServiceMetric;
                    return (
                      <div className="bg-zinc-950 border border-zinc-800 rounded-xl p-3 shadow-xl text-xs space-y-1">
                        <p className="font-semibold text-white">{item.serviceName}</p>
                        <p className="text-blue-400 font-medium">
                          {item.completedCount} atendimento(s) concluído(s)
                        </p>
                        <p className="text-emerald-400 font-bold">
                          {formatMoney(item.revenueCents)} gerados
                        </p>
                      </div>
                    );
                  }
                  return null;
                }}
              />
              <Bar dataKey="completedCount" radius={[0, 4, 4, 0]}>
                {data.map((_, index) => (
                  <Cell key={`cell-${index}`} fill={BAR_COLORS[index % BAR_COLORS.length]} />
                ))}
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </div>
      )}
    </div>
  );
}
