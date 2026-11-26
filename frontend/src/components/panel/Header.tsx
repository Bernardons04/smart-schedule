"use client";

import { Organization } from "@/lib/api/organizations";
import { OrgSwitcher } from "./OrgSwitcher";
import { createClient } from "@/lib/supabase/client";
import { useRouter } from "next/navigation";

interface HeaderProps {
  currentOrg: Organization;
  organizations: Organization[];
  userEmail: string;
}

export function Header({ currentOrg, organizations, userEmail }: HeaderProps) {
  const router = useRouter();

  async function handleSignOut() {
    const supabase = createClient();
    await supabase.auth.signOut();
    router.push("/login");
  }

  return (
    <header className="h-16 border-b border-zinc-800 bg-zinc-900/60 px-6 flex items-center justify-between shrink-0">
      <div className="flex items-center gap-4">
        <span className="font-bold text-white text-lg tracking-tight">SmartSchedule</span>
        <span className="text-zinc-600">/</span>
        <OrgSwitcher currentOrg={currentOrg} organizations={organizations} />
      </div>

      <div className="flex items-center gap-4">
        <span className="text-xs text-zinc-400">{userEmail}</span>
        <button
          onClick={handleSignOut}
          className="text-xs text-zinc-400 hover:text-white px-2.5 py-1.5 rounded border border-zinc-800 hover:bg-zinc-800 transition-colors"
        >
          Sair
        </button>
      </div>
    </header>
  );
}
