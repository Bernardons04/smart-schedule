"use client";

import { useState, useRef, useEffect } from "react";
import { useRouter } from "next/navigation";
import { Organization } from "@/lib/api/organizations";
import { ChevronDown, Plus } from "lucide-react";

interface OrgSwitcherProps {
  currentOrg: Organization;
  organizations: Organization[];
}

export function OrgSwitcher({ currentOrg, organizations }: OrgSwitcherProps) {
  const router = useRouter();
  const [isOpen, setIsOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    function handleClickOutside(event: MouseEvent) {
      if (
        containerRef.current &&
        !containerRef.current.contains(event.target as Node)
      ) {
        setIsOpen(false);
      }
    }
    document.addEventListener("mousedown", handleClickOutside);
    return () => document.removeEventListener("mousedown", handleClickOutside);
  }, []);

  const initials = currentOrg.name
    .split(" ")
    .map((w) => w[0])
    .slice(0, 2)
    .join("")
    .toUpperCase();

  return (
    <div className="relative w-full" ref={containerRef}>
      <button
        type="button"
        onClick={() => setIsOpen(!isOpen)}
        aria-haspopup="true"
        aria-expanded={isOpen}
        className="w-full flex items-center gap-2.5 p-2.5 rounded-[10px] bg-white/10 hover:bg-white/15 border border-[var(--side-line)] text-[var(--side-ink)] transition-colors text-left select-none cursor-pointer"
      >
        <span className="w-8 h-8 rounded-full bg-[var(--accent)] text-white font-bold text-xs flex items-center justify-center shrink-0">
          {initials}
        </span>
        <div className="flex-1 min-w-0">
          <span className="block font-semibold text-sm leading-tight truncate text-white">
            {currentOrg.name}
          </span>
          <span className="text-xs text-[var(--side-ink)] opacity-75">
            {currentOrg.role === "OWNER" ? "Proprietário" : "Colaborador"}
          </span>
        </div>
        <ChevronDown
          size={16}
          strokeWidth={1.8}
          className={`text-[var(--side-ink)] transition-transform shrink-0 ${
            isOpen ? "rotate-180" : ""
          }`}
        />
      </button>

      {isOpen && (
        <div
          role="menu"
          className="absolute left-0 right-0 top-[calc(100%+6px)] bg-[var(--surface)] text-[var(--ink)] border border-[var(--line)] rounded-[10px] shadow-[0_10px_30px_rgba(0,0,0,0.18)] p-1.5 z-50 animate-in fade-in zoom-in-95 duration-100"
        >
          <div className="max-h-56 overflow-y-auto space-y-0.5">
            {organizations.map((org) => {
              const orgInitials = org.name
                .split(" ")
                .map((w) => w[0])
                .slice(0, 2)
                .join("")
                .toUpperCase();
              const isCurrent = org.id === currentOrg.id;

              return (
                <button
                  key={org.id}
                  type="button"
                  onClick={() => {
                    setIsOpen(false);
                    router.push(`/panel/${org.id}`);
                  }}
                  className={`w-full flex items-center gap-2.5 p-2 rounded-[6px] text-left text-sm transition-colors cursor-pointer ${
                    isCurrent
                      ? "bg-[var(--brand-soft)] text-[var(--brand)] font-semibold"
                      : "hover:bg-[var(--brand-soft)]/60 text-[var(--ink)]"
                  }`}
                >
                  <span
                    className={`w-7 h-7 rounded-full text-xs font-bold flex items-center justify-center shrink-0 ${
                      isCurrent
                        ? "bg-[var(--brand)] text-white"
                        : "bg-[var(--line)] text-[var(--muted)]"
                    }`}
                  >
                    {orgInitials}
                  </span>
                  <div className="flex-1 min-w-0">
                    <p className="truncate leading-snug">{org.name}</p>
                    <p className="text-[11px] text-[var(--muted)] font-normal">
                      {org.role === "OWNER" ? "Proprietário" : "Colaborador"}
                    </p>
                  </div>
                </button>
              );
            })}
          </div>

          <div className="h-px bg-[var(--line)] my-1.5" />

          <button
            type="button"
            onClick={() => {
              setIsOpen(false);
              router.push("/panel/new");
            }}
            className="w-full flex items-center gap-2 p-2 rounded-[6px] text-sm font-semibold text-[var(--brand-text)] hover:bg-[var(--brand-soft)] transition-colors cursor-pointer"
          >
            <Plus size={16} strokeWidth={1.8} />
            <span>Criar organização</span>
          </button>
        </div>
      )}
    </div>
  );
}
