import { createClient } from "@/lib/supabase/server";
import { getOrganization } from "@/lib/api/organizations";

export default async function OrgDashboardPage({
  params,
}: {
  params: Promise<{ orgId: string }>;
}) {
  const { orgId } = await params;
  const supabase = await createClient();
  const {
    data: { session },
  } = await supabase.auth.getSession();

  let org = null;
  if (session?.access_token) {
    try {
      org = await getOrganization(session.access_token, orgId);
    } catch {
      // handled below
    }
  }

  return (
    <div className="max-w-5xl mx-auto space-y-6">
      <div className="p-6 rounded-2xl border border-zinc-800 bg-zinc-900/40">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl font-bold text-white mb-1">
              {org?.name || "Organização"}
            </h1>
            <p className="text-sm text-zinc-400">
              Link público para agendamentos:{" "}
              <span className="font-mono text-emerald-400">
                /empresa/{org?.slug || "..."}
              </span>
            </p>
          </div>
          <span className="self-start sm:self-auto px-3 py-1 rounded-full text-xs font-semibold bg-emerald-950 text-emerald-400 border border-emerald-800">
            {org?.role === "OWNER" ? "Proprietário" : "Colaborador"}
          </span>
        </div>
      </div>

      <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
        <div className="p-6 rounded-2xl border border-zinc-800 bg-zinc-900/30">
          <span className="text-xs font-medium text-zinc-500 uppercase tracking-wider">
            Antecedência Mínima
          </span>
          <p className="text-2xl font-bold text-white mt-2">
            {org?.cancellationNoticeHours ?? 2}h
          </p>
          <p className="text-xs text-zinc-400 mt-1">Para cancelamento pelo cliente</p>
        </div>

        <div className="p-6 rounded-2xl border border-zinc-800 bg-zinc-900/30">
          <span className="text-xs font-medium text-zinc-500 uppercase tracking-wider">
            Telefone de Contato
          </span>
          <p className="text-lg font-bold text-white mt-2">
            {org?.contactPhone || "Não configurado"}
          </p>
          <p className="text-xs text-zinc-400 mt-1">Exibido na página pública</p>
        </div>

        <div className="p-6 rounded-2xl border border-zinc-800 bg-zinc-900/30">
          <span className="text-xs font-medium text-zinc-500 uppercase tracking-wider">
            Endereço
          </span>
          <p className="text-sm font-medium text-white mt-2 line-clamp-2">
            {org?.addressText || "Não informado"}
          </p>
          <p className="text-xs text-zinc-400 mt-1">Localização física</p>
        </div>
      </div>
    </div>
  );
}
