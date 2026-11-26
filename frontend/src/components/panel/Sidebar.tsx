"use client";

import Link from "next/link";
import { useParams, usePathname } from "next/navigation";

export function Sidebar() {
  const params = useParams();
  const pathname = usePathname();
  const orgId = params.orgId as string;

  const links = [
    { label: "Visão Geral", href: `/panel/${orgId}`, active: pathname === `/panel/${orgId}` },
    { label: "Agendamentos", href: `/panel/${orgId}/bookings`, active: pathname.startsWith(`/panel/${orgId}/bookings`) },
    { label: "Serviços", href: `/panel/${orgId}/services`, active: pathname.startsWith(`/panel/${orgId}/services`) },
    { label: "Profissionais", href: `/panel/${orgId}/professionals`, active: pathname.startsWith(`/panel/${orgId}/professionals`) },
    { label: "Membros da Equipe", href: `/panel/${orgId}/members`, active: pathname === `/panel/${orgId}/members` },
  ];

  const disabledLinks = [
    { label: "Configurações", tooltip: "Disponível em breve" },
  ];

  return (
    <aside className="w-64 border-r border-zinc-800 bg-zinc-900/40 p-4 flex flex-col justify-between shrink-0">
      <div className="space-y-6">
        <div className="px-2">
          <span className="text-xs uppercase tracking-wider font-semibold text-zinc-500">
            Menu Operacional
          </span>
        </div>

        <nav className="space-y-1">
          {links.map((link) => (
            <Link
              key={link.href}
              href={link.href}
              className={`block px-3 py-2 rounded-lg text-sm font-medium transition-colors ${
                link.active
                  ? "bg-zinc-800 text-white"
                  : "text-zinc-400 hover:text-white hover:bg-zinc-800/50"
              }`}
            >
              {link.label}
            </Link>
          ))}

          {disabledLinks.map((item) => (
            <div
              key={item.label}
              title={item.tooltip}
              className="px-3 py-2 rounded-lg text-sm font-medium text-zinc-600 cursor-not-allowed flex items-center justify-between"
            >
              <span>{item.label}</span>
              <span className="text-[10px] bg-zinc-800/80 text-zinc-500 px-1.5 py-0.5 rounded">Fase futura</span>
            </div>
          ))}
        </nav>
      </div>

      <div className="pt-4 border-t border-zinc-800/60 text-xs text-zinc-500 px-2">
        SmartSchedule v0.3.0
      </div>
    </aside>
  );
}
