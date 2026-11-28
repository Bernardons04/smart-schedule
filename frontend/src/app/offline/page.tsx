"use client";

import Link from "next/link";

export default function OfflinePage() {
  return (
    <main className="min-h-screen flex flex-col items-center justify-center p-6 bg-[var(--bg)] text-[var(--ink)]">
      <div className="w-full max-w-md p-8 rounded-3xl border border-[var(--line)] bg-[var(--surface)] shadow-2xl text-center space-y-6">
        <div className="mx-auto w-16 h-16 rounded-[10px] bg-amber-500/10 border border-amber-500/20 text-amber-400 flex items-center justify-center text-3xl">
          📡
        </div>

        <div className="space-y-2">
          <h1 className="text-2xl font-bold tracking-tight text-[var(--ink)]">
            Sem conexão com a internet
          </h1>
          <p className="text-sm text-[var(--muted)] leading-relaxed">
            O SmartSchedule precisa de uma conexão ativa para consultar disponibilidades e gerenciar agendamentos em tempo real.
          </p>
        </div>

        <div className="p-4 rounded-[10px] bg-[var(--surface)]/90 border border-[var(--line)] text-xs text-[var(--muted)] space-y-1 text-left">
          <p className="font-semibold text-[var(--ink)]">Dicas para reconectar:</p>
          <ul className="list-disc list-inside space-y-1 text-[var(--muted)]">
            <li>Verifique se o Wi-Fi ou dados móveis estão ativos.</li>
            <li>Desative o modo avião se estiver habilitado.</li>
          </ul>
        </div>

        <div className="flex flex-col gap-3 pt-2">
          <button
            onClick={() => window.location.reload()}
            className="w-full py-3 px-4 rounded-[10px] bg-blue-600 hover:bg-blue-500 active:bg-blue-700 text-[var(--ink)] font-medium text-sm transition-colors shadow-lg shadow-blue-500/20"
          >
            Tentar reconectar
          </button>

          <Link
            href="/"
            className="w-full py-2.5 px-4 rounded-[10px] border border-[var(--line)] hover:bg-[var(--brand-soft)]/60 text-[var(--muted)] hover:text-[var(--ink)] text-xs font-medium transition-colors"
          >
            Voltar ao início
          </Link>
        </div>

        <div className="text-[11px] text-[var(--muted)]">
          SmartSchedule PWA • Modo Offline Seguro
        </div>
      </div>
    </main>
  );
}

