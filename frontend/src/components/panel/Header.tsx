"use client";

import { Organization } from "@/lib/api/organizations";
import { createClient } from "@/lib/supabase/client";
import { useRouter } from "next/navigation";
import { Menu, LogOut, ExternalLink } from "lucide-react";
import Link from "next/link";

interface HeaderProps {
  currentOrg: Organization;
  organizations: Organization[];
  userEmail: string;
  onMenuOpen?: () => void;
}

export function Header({ currentOrg, userEmail, onMenuOpen }: HeaderProps) {
  const router = useRouter();

  async function handleSignOut() {
    const supabase = createClient();
    await supabase.auth.signOut();
    router.push("/login");
  }

  return (
    <header className="h-14 bg-[var(--surface)] border-b border-[var(--line)] px-4 flex items-center justify-between shrink-0 sticky top-0 z-20">
      <div className="flex items-center gap-3">
        {onMenuOpen && (
          <button
            type="button"
            onClick={onMenuOpen}
            aria-label="Abrir menu de navegação"
            className="md:hidden p-1.5 -ml-1.5 text-[var(--ink)] hover:bg-[var(--brand-soft)] rounded-md transition cursor-pointer"
          >
            <Menu size={20} strokeWidth={1.8} />
          </button>
        )}
        <div className="flex items-center gap-2">
          <span className="font-bold text-[var(--brand-text)] text-base tracking-tight">
            SmartSchedule
          </span>
          <span className="text-[var(--muted)] text-xs hidden sm:inline">/</span>
          <span className="text-xs font-medium text-[var(--muted)] hidden sm:inline truncate max-w-[200px]">
            {currentOrg.name}
          </span>
        </div>
      </div>

      <div className="flex items-center gap-3">
        <Link
          href={`/schedule/${currentOrg.slug}`}
          target="_blank"
          rel="noopener noreferrer"
          className="inline-flex items-center gap-1.5 text-xs font-medium text-[var(--brand-text)] hover:underline px-2.5 py-1.5 rounded-[6px] hover:bg-[var(--brand-soft)] transition"
        >
          <span>Página pública</span>
          <ExternalLink size={13} strokeWidth={1.8} />
        </Link>

        <button
          type="button"
          onClick={handleSignOut}
          title="Encerrar sessão"
          className="inline-flex items-center gap-1.5 text-xs text-[var(--muted)] hover:text-[var(--bad)] hover:border-red-200 hover:bg-red-50/50 px-2.5 py-1 rounded-[6px] border border-[var(--line)] transition cursor-pointer"
        >
          <LogOut size={13} strokeWidth={1.8} />
          <span>Sair</span>
        </button>
      </div>
    </header>
  );
}
