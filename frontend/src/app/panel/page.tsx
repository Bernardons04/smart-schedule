import { createClient } from "@/lib/supabase/server";
import { getOrganizations } from "@/lib/api/organizations";
import { redirect } from "next/navigation";
import Link from "next/link";
import { Building2, ArrowRight, Plus, Phone, MapPin, ExternalLink, ShieldCheck } from "lucide-react";

export default async function PanelPage() {
  const supabase = await createClient();
  const {
    data: { session },
  } = await supabase.auth.getSession();

  if (!session?.access_token) {
    redirect("/login");
  }

  let orgs = [];
  try {
    orgs = await getOrganizations(session.access_token);
  } catch {
    redirect("/panel/new");
  }

  if (!orgs || orgs.length === 0) {
    redirect("/panel/new");
  }

  return (
    <main className="flex-1 flex flex-col items-center justify-center p-6 md:p-12">
      <div className="w-full max-w-4xl space-y-8">
        {/* Header */}
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 pb-6 border-b border-[var(--line)]">
          <div>
            <div className="flex items-center gap-2 mb-1">
              <span className="font-extrabold text-[var(--brand)] text-xl tracking-tight">SmartSchedule</span>
            </div>
            <h1 className="text-2xl font-bold tracking-tight text-[var(--ink)]">
              Seus Estabelecimentos
            </h1>
            <p className="text-sm text-[var(--muted)] mt-0.5">
              Selecione uma organização para acessar o painel de controle operacional.
            </p>
          </div>

          <Link
            href="/panel/new"
            className="self-start sm:self-auto inline-flex items-center gap-2 px-4 py-2.5 rounded-lg bg-[var(--accent)] text-white hover:opacity-90 font-semibold text-sm transition shadow-sm"
          >
            <Plus size={16} strokeWidth={2} />
            <span>Novo Estabelecimento</span>
          </Link>
        </div>

        {/* Organizations Cards Grid */}
        <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
          {orgs.map((org) => {
            const isOwner = org.role === "OWNER";
            return (
              <div
                key={org.id}
                className="rounded-[12px] border border-[var(--line)] bg-[var(--surface)] hover:border-[var(--brand)] transition shadow-sm flex flex-col justify-between overflow-hidden group"
              >
                <div className="p-6 space-y-4">
                  {/* Card Title & Role */}
                  <div className="flex items-start justify-between gap-3">
                    <div className="flex items-center gap-3 min-w-0">
                      <div className="w-11 h-11 rounded-lg bg-[var(--brand-soft)] text-[var(--brand)] flex items-center justify-center shrink-0">
                        <Building2 size={22} strokeWidth={1.8} />
                      </div>
                      <div className="min-w-0">
                        <h2 className="text-base font-bold text-[var(--ink)] truncate group-hover:text-[var(--brand)] transition-colors">
                          {org.name}
                        </h2>
                        <a
                          href={`/schedule/${org.slug}`}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="text-xs text-[var(--muted)] hover:text-[var(--brand)] hover:underline inline-flex items-center gap-1 font-mono truncate"
                        >
                          /schedule/{org.slug}
                          <ExternalLink size={10} strokeWidth={1.8} />
                        </a>
                      </div>
                    </div>

                    <span
                      className={`inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] font-semibold shrink-0 ${
                        isOwner
                          ? "bg-[var(--brand-soft)] text-[var(--brand)] border border-[var(--line)]"
                          : "bg-zinc-100 text-zinc-700 border border-zinc-200"
                      }`}
                    >
                      <ShieldCheck size={12} strokeWidth={1.8} />
                      {isOwner ? "Proprietário" : "Colaborador"}
                    </span>
                  </div>

                  {/* Organization Details */}
                  <div className="space-y-2 pt-2 text-xs text-[var(--muted)] border-t border-[var(--line)]">
                    <div className="flex items-center gap-2">
                      <Phone size={13} strokeWidth={1.8} className="shrink-0 text-[var(--muted)]" />
                      <span className="truncate">
                        {org.contactPhone ? org.contactPhone : "Telefone não informado"}
                      </span>
                    </div>
                    <div className="flex items-center gap-2">
                      <MapPin size={13} strokeWidth={1.8} className="shrink-0 text-[var(--muted)]" />
                      <span className="truncate">
                        {org.addressText ? org.addressText : "Endereço não configurado"}
                      </span>
                    </div>
                  </div>
                </div>

                {/* Card Action Link */}
                <Link
                  href={`/panel/${org.id}`}
                  className="px-6 py-3.5 bg-[var(--bg)] border-t border-[var(--line)] flex items-center justify-between text-xs font-semibold text-[var(--brand)] hover:bg-[var(--brand-soft)] transition"
                >
                  <span>Acessar Painel</span>
                  <ArrowRight
                    size={16}
                    strokeWidth={2}
                    className="group-hover:translate-x-1 transition-transform"
                  />
                </Link>
              </div>
            );
          })}
        </div>
      </div>
    </main>
  );
}
