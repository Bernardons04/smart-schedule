"use client";

import { useState, useRef, useEffect } from "react";
import Link from "next/link";
import Image from "next/image";
import { useParams, usePathname, useRouter } from "next/navigation";
import {
  Home,
  Calendar,
  Users,
  Scissors,
  BarChart2,
  Globe,
  X,
  LogOut,
  Download,
  ChevronUp,
} from "lucide-react";
import { Organization } from "@/lib/api/organizations";
import { OrgSwitcher } from "./OrgSwitcher";
import { createClient } from "@/lib/supabase/client";

interface SidebarProps {
  currentOrg: Organization;
  organizations: Organization[];
  userEmail: string;
  userAvatarUrl?: string | null;
  className?: string;
  isDrawer?: boolean;
  onClose?: () => void;
}

export function Sidebar({
  currentOrg,
  organizations,
  userEmail,
  userAvatarUrl,
  className = "",
  isDrawer = false,
  onClose,
}: SidebarProps) {
  const params = useParams();
  const pathname = usePathname();
  const router = useRouter();
  const orgId = (params.orgId as string) || currentOrg.id;

  const [isUserMenuOpen, setIsUserMenuOpen] = useState(false);
  const userMenuRef = useRef<HTMLDivElement>(null);

  // Close dropup when clicking outside
  useEffect(() => {
    function handleClickOutside(event: MouseEvent) {
      if (
        userMenuRef.current &&
        !userMenuRef.current.contains(event.target as Node)
      ) {
        setIsUserMenuOpen(false);
      }
    }
    document.addEventListener("mousedown", handleClickOutside);
    return () => document.removeEventListener("mousedown", handleClickOutside);
  }, []);

  async function handleSignOut() {
    const supabase = createClient();
    await supabase.auth.signOut();
    router.push("/login");
  }

  const links = [
    {
      label: "Visão Geral",
      href: `/panel/${orgId}`,
      icon: Home,
      active: pathname === `/panel/${orgId}`,
    },
    {
      label: "Agenda",
      href: `/panel/${orgId}/bookings`,
      icon: Calendar,
      active: pathname.startsWith(`/panel/${orgId}/bookings`),
    },
    {
      label: "Dashboard",
      href: `/panel/${orgId}/dashboard`,
      icon: BarChart2,
      active: pathname.startsWith(`/panel/${orgId}/dashboard`),
    },
    {
      label: "Serviços",
      href: `/panel/${orgId}/services`,
      icon: Scissors,
      active: pathname.startsWith(`/panel/${orgId}/services`),
    },
    {
      label: "Equipe",
      href: `/panel/${orgId}/professionals`,
      icon: Users,
      active: pathname.startsWith(`/panel/${orgId}/professionals`) || pathname.startsWith(`/panel/${orgId}/members`),
    },
    {
      label: "Página pública",
      href: `/panel/${orgId}/public-page`,
      icon: Globe,
      active: pathname.startsWith(`/panel/${orgId}/public-page`),
    },
  ];

  const userInitials = userEmail
    ? userEmail.slice(0, 2).toUpperCase()
    : "US";

  return (
    <aside
      className={`w-[264px] bg-[var(--side)] text-[var(--side-ink)] p-3 flex flex-col justify-between shrink-0 h-full border-r border-[var(--side-line)] select-none ${className}`}
    >
      <div className="space-y-4">
        {/* Brand Header */}
        <div className="flex items-center justify-between px-2 pt-2">
          <div className="flex items-center gap-2">
            <span className="font-extrabold text-white text-lg tracking-tight">
              SmartSchedule
            </span>
          </div>
          {isDrawer && onClose && (
            <button
              type="button"
              onClick={onClose}
              aria-label="Fechar menu"
              className="p-1 rounded-md hover:bg-white/10 transition text-white cursor-pointer"
            >
              <X size={18} strokeWidth={1.8} />
            </button>
          )}
        </div>

        {/* Organization Switcher inside Sidebar */}
        <div className="pt-1">
          <OrgSwitcher currentOrg={currentOrg} organizations={organizations} />
        </div>

        {/* Navigation items */}
        <nav className="space-y-0.5 pt-2">
          {links.map((link) => {
            const Icon = link.icon;
            return (
              <Link
                key={link.href}
                href={link.href}
                onClick={() => {
                  if (isDrawer && onClose) {
                    onClose();
                  }
                }}
                className={`flex items-center gap-3 px-3 py-2.5 rounded-[8px] text-sm font-medium transition-colors ${
                  link.active
                    ? "bg-[var(--side-ink)] text-[var(--brand)] font-semibold shadow-sm"
                    : "text-[var(--side-ink)]/85 hover:text-white hover:bg-white/10"
                }`}
              >
                <Icon size={18} strokeWidth={1.8} className="shrink-0" />
                <span>{link.label}</span>
              </Link>
            );
          })}
        </nav>
      </div>

      {/* Connected user section in footer with Dropup */}
      <div className="relative pt-3 border-t border-[var(--side-line)] mt-auto" ref={userMenuRef}>
        {isUserMenuOpen && (
          <div
            role="menu"
            className="absolute left-0 right-0 bottom-[calc(100%+8px)] bg-[var(--surface)] text-[var(--ink)] border border-[var(--line)] rounded-[10px] shadow-[0_10px_30px_rgba(0,0,0,0.18)] p-1.5 z-50 animate-in fade-in zoom-in-95 duration-100"
          >
            <div className="px-2.5 py-1.5 border-b border-[var(--line)] mb-1">
              <p className="text-xs font-bold text-[var(--ink)] truncate">
                {userEmail.split("@")[0]}
              </p>
              <p className="text-[11px] text-[var(--muted)] truncate">
                {userEmail}
              </p>
            </div>

            <button
              type="button"
              onClick={() => {
                setIsUserMenuOpen(false);
                // Dispatch custom event to trigger PWA install prompt if registered
                window.dispatchEvent(new Event("beforeinstallprompt-trigger"));
              }}
              className="w-full flex items-center gap-2 p-2 rounded-[6px] text-xs font-medium text-[var(--ink)] hover:bg-[var(--brand-soft)] hover:text-[var(--brand)] transition-colors cursor-pointer text-left"
            >
              <Download size={14} strokeWidth={1.8} />
              <span>Instalar app (PWA)</span>
            </button>

            <button
              type="button"
              onClick={handleSignOut}
              className="w-full flex items-center gap-2 p-2 rounded-[6px] text-xs font-medium text-[var(--bad)] hover:bg-red-50 transition-colors cursor-pointer text-left"
            >
              <LogOut size={14} strokeWidth={1.8} />
              <span>Sair da conta</span>
            </button>
          </div>
        )}

        <button
          type="button"
          onClick={() => setIsUserMenuOpen(!isUserMenuOpen)}
          aria-haspopup="true"
          aria-expanded={isUserMenuOpen}
          className="w-full flex items-center gap-2.5 p-2 rounded-[8px] hover:bg-white/10 transition-colors text-left cursor-pointer"
        >
          <div className="relative w-8 h-8 rounded-full overflow-hidden bg-[var(--accent)] text-white font-bold text-xs flex items-center justify-center shrink-0">
            {userAvatarUrl ? (
              <Image
                src={userAvatarUrl}
                alt={userEmail}
                fill
                className="object-cover"
              />
            ) : (
              userInitials
            )}
          </div>
          <div className="flex-1 min-w-0">
            <p className="text-xs font-semibold text-white truncate leading-tight">
              {userEmail.split("@")[0]}
            </p>
            <p className="text-[11px] text-[var(--side-ink)] opacity-70 truncate">
              {userEmail}
            </p>
          </div>
          <ChevronUp
            size={14}
            strokeWidth={1.8}
            className={`text-[var(--side-ink)] transition-transform shrink-0 ${
              isUserMenuOpen ? "rotate-180" : ""
            }`}
          />
        </button>
      </div>
    </aside>
  );
}
