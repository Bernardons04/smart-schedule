"use client";

import { useRouter } from "next/navigation";
import { Organization } from "@/lib/api/organizations";

interface OrgSwitcherProps {
  currentOrg: Organization;
  organizations: Organization[];
}

export function OrgSwitcher({ currentOrg, organizations }: OrgSwitcherProps) {
  const router = useRouter();

  return (
    <div className="flex items-center gap-2">
      <select
        value={currentOrg.id}
        onChange={(e) => {
          if (e.target.value === "new") {
            router.push("/panel/new");
          } else {
            router.push(`/panel/${e.target.value}`);
          }
        }}
        className="px-3 py-1.5 rounded-lg bg-zinc-900 border border-zinc-800 text-white text-sm focus:outline-none focus:ring-1 focus:ring-emerald-500 cursor-pointer"
      >
        {organizations.map((org) => (
          <option key={org.id} value={org.id}>
            {org.name} ({org.role === "OWNER" ? "Proprietário" : "Colaborador"})
          </option>
        ))}
        <option value="new">+ Nova Organização</option>
      </select>
    </div>
  );
}
