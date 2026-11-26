"use client";

import React from "react";
import {
  PieChart,
  Pie,
  Cell,
  Tooltip,
  ResponsiveContainer,
  Legend,
} from "recharts";
import { StatusDistributionPoint } from "@/lib/api/metrics";

export interface StatusDistributionChartProps {
  data: StatusDistributionPoint[];
}

const STATUS_CONFIG: Record<
  StatusDistributionPoint["status"],
  { label: string; color: string }
> = {
  COMPLETED: { label: "Concluído", color: "#3b82f6" },
  CONFIRMED: { label: "Confirmado", color: "#10b981" },
  NO_SHOW: { label: "Não Compareceu", color: "#f59e0b" },
  CANCELED: { label: "Cancelado", color: "#71717a" },
};

export function StatusDistributionChart({ data }: StatusDistributionChartProps) {
  const chartData = data
    .filter((d) => d.count > 0)
    .map((d) => ({
      name: STATUS_CONFIG[d.status]?.label || d.status,
      count: d.count,
      percentage: d.percentage,
      color: STATUS_CONFIG[d.status]?.color || "#71717a",
    }));

  const total = chartData.reduce((acc, curr) => acc + curr.count, 0);

  return (
    <div className="p-6 rounded-2xl border border-zinc-800 bg-zinc-900/40 space-y-4">
      <div>
        <h2 className="text-base font-bold text-white">Distribuição por Status</h2>
        <p className="text-xs text-zinc-400 mt-0.5">
          Proporção de agendamentos registrados no período
        </p>
      </div>

      {total === 0 ? (
        <div className="h-64 flex flex-col items-center justify-center text-center p-6 border border-dashed border-zinc-800 rounded-xl">
          <span className="text-2xl mb-2">🎯</span>
          <p className="text-sm font-medium text-zinc-400">Nenhum agendamento registrado</p>
          <p className="text-xs text-zinc-600 mt-1">
            Os agendamentos do período selecionado serão categorizados aqui.
          </p>
        </div>
      ) : (
        <div className="h-64 w-full">
          <ResponsiveContainer width="100%" height="100%">
            <PieChart>
              <Pie
                data={chartData}
                innerRadius={55}
                outerRadius={80}
                paddingAngle={4}
                dataKey="count"
              >
                {chartData.map((entry, index) => (
                  <Cell key={`cell-${index}`} fill={entry.color} />
                ))}
              </Pie>
              <Tooltip
                content={({ active, payload }) => {
                  if (active && payload && payload.length) {
                    const item = payload[0].payload as {
                      name: string;
                      count: number;
                      percentage: number;
                    };
                    return (
                      <div className="bg-zinc-950 border border-zinc-800 rounded-xl p-3 shadow-xl text-xs space-y-1">
                        <p className="font-semibold text-white">{item.name}</p>
                        <p className="text-zinc-300">
                          {item.count} agendamento(s) ({item.percentage.toFixed(1)}%)
                        </p>
                      </div>
                    );
                  }
                  return null;
                }}
              />
              <Legend
                verticalAlign="bottom"
                height={36}
                formatter={(val) => <span className="text-xs text-zinc-400">{val}</span>}
              />
            </PieChart>
          </ResponsiveContainer>
        </div>
      )}
    </div>
  );
}
