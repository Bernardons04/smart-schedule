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
  LabelList,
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

  // Filter out services with 0 completedCount if any, and check if there's real data
  const validData = (data || []).filter((item) => item.completedCount > 0);
  const hasData = validData.length > 0;

  // Compute maximum count to define domain and margin
  const maxCount = hasData ? Math.max(...validData.map((d) => d.completedCount)) : 0;

  return (
    <div className="p-6 rounded-[10px] border border-[var(--line)] bg-[var(--surface)] space-y-4">
      <div>
        <h2 className="text-base font-bold text-[var(--ink)]">Serviços Mais Realizados</h2>
        <p className="text-xs text-[var(--muted)] mt-0.5">
          Ranking exclusivo de atendimentos concluídos (COMPLETED) no período
        </p>
      </div>

      {!hasData ? (
        <div className="h-64 flex flex-col items-center justify-center text-center p-6 border border-dashed border-[var(--line)] rounded-[10px]">
          <span className="text-2xl mb-2">✂️</span>
          <p className="text-sm font-medium text-[var(--muted)]">Nenhum serviço realizado ainda</p>
          <p className="text-xs text-[var(--muted)] mt-1">
            Os serviços finalizados com sucesso aparecerão no ranking.
          </p>
        </div>
      ) : (
        <div className="h-64 w-full">
          <ResponsiveContainer width="100%" height="100%">
            <BarChart
              layout="vertical"
              data={validData}
              margin={{ top: 5, right: 35, left: 10, bottom: 5 }}
            >
              <XAxis
                type="number"
                stroke="#71717a"
                fontSize={11}
                tickLine={false}
                axisLine={false}
                allowDecimals={false}
                domain={[0, (dataMax: number) => Math.max(dataMax + Math.ceil(dataMax * 0.15), dataMax + 1, 2)]}
              />
              <YAxis
                type="category"
                dataKey="serviceName"
                stroke="#71717a"
                fontSize={11}
                tickLine={false}
                axisLine={false}
                width={125}
              />
              <Tooltip
                content={({ active, payload }) => {
                  if (active && payload && payload.length) {
                    const item = payload[0].payload as TopServiceMetric;
                    return (
                      <div className="bg-[var(--bg)] border border-[var(--line)] rounded-[10px] p-3 shadow-xl text-xs space-y-1">
                        <p className="font-semibold text-[var(--ink)]">{item.serviceName}</p>
                        <p className="text-blue-400 font-medium">
                          {item.completedCount} atendimento(s) concluído(s)
                        </p>
                        <p className="text-[var(--ok)] font-bold">
                          {formatMoney(item.revenueCents)} gerados
                        </p>
                      </div>
                    );
                  }
                  return null;
                }}
              />
              <Bar dataKey="completedCount" radius={[0, 4, 4, 0]}>
                <LabelList
                  dataKey="completedCount"
                  position="right"
                  fill="var(--muted)"
                  fontSize={11}
                  fontWeight={600}
                  formatter={(val: unknown) => `${val}`}
                />
                {validData.map((_, index) => (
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

