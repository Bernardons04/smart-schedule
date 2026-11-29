"use client";

import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { createClient } from "@/lib/supabase/client";
import type { User } from "@supabase/supabase-js";

interface NavUserMenuProps {
  user: User | null;
}

export default function NavUserMenu({ user }: NavUserMenuProps) {
  const [open, setOpen] = useState(false);
  const menuRef = useRef<HTMLDivElement>(null);
  const router = useRouter();

  useEffect(() => {
    function handleClickOutside(event: MouseEvent) {
      if (menuRef.current && !menuRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    }
    if (open) {
      document.addEventListener("mousedown", handleClickOutside);
    }
    return () => {
      document.removeEventListener("mousedown", handleClickOutside);
    };
  }, [open]);

  if (!user) {
    return (
      <Link
        href="/panel"
        className="inline-flex items-center justify-center rounded-full text-nowrap bg-side-ink px-4 py-1.5 text-[14px] font-semibold text-brand transition hover:brightness-95"
      >
        Acessar painel
      </Link>
    );
  }

  const avatarUrl = user.user_metadata?.avatar_url as string | undefined;
  const fullName = (user.user_metadata?.full_name as string | undefined) || user.email || "";
  const initial = fullName.trim().charAt(0).toUpperCase() || "U";

  const handleLogout = async () => {
    const supabase = createClient();
    await supabase.auth.signOut();
    setOpen(false);
    router.refresh();
    router.push("/");
  };

  return (
    <div className="relative" ref={menuRef}>
      <button
        type="button"
        onClick={() => setOpen((prev) => !prev)}
        aria-label="Menu do usuário"
        className="group flex items-center gap-1.5 rounded-full p-0.5 transition hover:opacity-90 focus:outline-none focus:ring-2 focus:ring-accent"
      >
        <div className="flex h-9 w-9 items-center justify-center overflow-hidden rounded-full border border-side-line bg-side">
          {avatarUrl ? (
            // eslint-disable-next-line @next/next/no-img-element
            <img
              src={avatarUrl}
              alt="Foto de perfil"
              className="h-full w-full object-cover"
            />
          ) : (
            <span className="text-[13px] font-semibold text-side-ink">
              {initial}
            </span>
          )}
        </div>
        <svg
          className={`h-3.5 w-3.5 text-side-ink/70 transition-transform duration-200 ease-out group-hover:text-side-ink ${
            open ? "rotate-180" : "rotate-0"
          }`}
          fill="none"
          viewBox="0 0 24 24"
          stroke="currentColor"
          strokeWidth={2.5}
          aria-hidden="true"
        >
          <path strokeLinecap="round" strokeLinejoin="round" d="M19 9l-7 7-7-7" />
        </svg>
      </button>

      {open && (
        <div className="absolute right-0 mt-2 w-40 overflow-hidden rounded-xl border border-side-line bg-brand p-1 shadow-2xl backdrop-blur">
          <Link
            href="/panel"
            onClick={() => setOpen(false)}
            className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-[14px] font-medium text-side-ink/90 transition hover:bg-side-line/40 hover:text-side-ink"
          >
            Painel
          </Link>
          <button
            type="button"
            onClick={handleLogout}
            className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-[14px] font-medium text-rose-400 transition hover:bg-rose-500/10 hover:text-rose-300"
          >
            Sair
          </button>
        </div>
      )}
    </div>
  );
}
