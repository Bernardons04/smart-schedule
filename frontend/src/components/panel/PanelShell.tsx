"use client";

import { useState } from "react";
import { Organization } from "@/lib/api/organizations";
import { Sidebar } from "./Sidebar";
import { Menu } from "lucide-react";

interface PanelShellProps {
  currentOrg: Organization;
  organizations: Organization[];
  userEmail: string;
  userAvatarUrl?: string | null;
  children: React.ReactNode;
}

export function PanelShell({
  currentOrg,
  organizations,
  userEmail,
  userAvatarUrl,
  children,
}: PanelShellProps) {
  const [isMobileMenuOpen, setIsMobileMenuOpen] = useState(false);

  return (
    <div data-custom-scrollbar className="flex-1 flex h-screen overflow-hidden bg-[var(--bg)] text-[var(--ink)]">
      {/* Desktop sidebar — fixed 264px */}
      <Sidebar
        currentOrg={currentOrg}
        organizations={organizations}
        userEmail={userEmail}
        userAvatarUrl={userAvatarUrl}
        className="hidden md:flex h-full shrink-0"
      />

      {/* Mobile drawer overlay */}
      {isMobileMenuOpen && (
        <div
          className="fixed inset-0 z-40 md:hidden"
          aria-modal="true"
          role="dialog"
          aria-label="Menu de navegação"
        >
          {/* Backdrop / scrim */}
          <div
            className="absolute inset-0 bg-black/40 backdrop-blur-xs transition-opacity"
            onClick={() => setIsMobileMenuOpen(false)}
            aria-hidden="true"
          />

          {/* Drawer panel */}
          <div className="relative z-50 h-full w-[280px] flex flex-col shadow-2xl">
            <Sidebar
              currentOrg={currentOrg}
              organizations={organizations}
              userEmail={userEmail}
              userAvatarUrl={userAvatarUrl}
              className="flex"
              isDrawer
              onClose={() => setIsMobileMenuOpen(false)}
            />
          </div>
        </div>
      )}

      {/* Main Content Area */}
      <div className="flex-1 flex flex-col min-w-0 h-screen overflow-y-auto">
        {/* Mobile topbar: only displayed on small screens to open the drawer */}
        <div className="md:hidden flex items-center justify-between p-3.5 bg-[var(--surface)] border-b border-[var(--line)] sticky top-0 z-20">
          <button
            type="button"
            onClick={() => setIsMobileMenuOpen(true)}
            aria-label="Abrir menu de navegação"
            className="p-1.5 -ml-1 text-[var(--ink)] hover:bg-[var(--brand-soft)] rounded-md transition cursor-pointer flex items-center gap-2"
          >
            <Menu size={20} strokeWidth={1.8} />
            <span className="font-extrabold text-[var(--brand)] text-sm">SmartSchedule</span>
          </button>
          <span className="text-xs text-[var(--muted)] font-medium truncate max-w-[160px]">
            {currentOrg.name}
          </span>
        </div>

        <main className="flex-1 p-5 md:p-8">
          <div className="max-w-7xl mx-auto w-full">{children}</div>
        </main>
      </div>
    </div>
  );
}
