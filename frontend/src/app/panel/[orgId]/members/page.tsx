"use client";

import { useEffect, useState } from "react";
import { useParams } from "next/navigation";
import { createClient } from "@/lib/supabase/client";
import {
  Member,
  getOrganizationMembers,
  inviteMember,
  deactivateMember,
} from "@/lib/api/organizations";

export default function MembersPage() {
  const params = useParams();
  const orgId = params.orgId as string;

  const [members, setMembers] = useState<Member[]>([]);
  const [email, setEmail] = useState("");
  const [loading, setLoading] = useState(false);
  const [actionLoading, setActionLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  async function loadMembers() {
    setLoading(true);
    try {
      const supabase = createClient();
      const { data: { session } } = await supabase.auth.getSession();
      if (!session?.access_token) return;

      const data = await getOrganizationMembers(session.access_token, orgId);
      setMembers(data);
    } catch (err: any) {
      setError(err.message || "Erro ao carregar membros");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    if (orgId) {
      loadMembers();
    }
  }, [orgId]);

  async function handleInvite(e: React.FormEvent) {
    e.preventDefault();
    setActionLoading(true);
    setError(null);
    setSuccess(null);

    try {
      const supabase = createClient();
      const { data: { session } } = await supabase.auth.getSession();
      if (!session?.access_token) return;

      await inviteMember(session.access_token, orgId, email.trim());
      setSuccess("Colaborador convidado com sucesso!");
      setEmail("");
      loadMembers();
    } catch (err: any) {
      setError(err.message || "Erro ao convidar colaborador");
    } finally {
      setActionLoading(false);
    }
  }

  async function handleDeactivate(userId: string) {
    if (!confirm("Tem certeza que deseja desativar este membro da organização?")) {
      return;
    }

    setActionLoading(true);
    setError(null);
    setSuccess(null);

    try {
      const supabase = createClient();
      const { data: { session } } = await supabase.auth.getSession();
      if (!session?.access_token) return;

      await deactivateMember(session.access_token, orgId, userId);
      setSuccess("Membro desativado com sucesso.");
      loadMembers();
    } catch (err: any) {
      setError(err.message || "Erro ao desativar membro");
    } finally {
      setActionLoading(false);
    }
  }

  return (
    <div className="max-w-4xl mx-auto space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-white mb-1">Membros da Organização</h1>
        <p className="text-sm text-zinc-400">
          Gerencie proprietários e colaboradores vinculados ao estabelecimento.
        </p>
      </div>

      {error && (
        <div className="p-3 rounded-lg bg-red-950/50 border border-red-800 text-red-200 text-sm">
          {error}
        </div>
      )}

      {success && (
        <div className="p-3 rounded-lg bg-emerald-950/50 border border-emerald-800 text-emerald-200 text-sm">
          {success}
        </div>
      )}

      {/* Invite collaborator box */}
      <div className="p-6 rounded-2xl border border-zinc-800 bg-zinc-900/40">
        <h2 className="text-base font-semibold text-white mb-2">
          Adicionar Colaborador
        </h2>
        <p className="text-xs text-zinc-400 mb-4">
          Pré-cadastre um colaborador pelo e-mail verificado. O perfil de colaborador será vinculado automaticamente quando ele realizar login.
        </p>

        <form onSubmit={handleInvite} className="flex gap-3">
          <input
            type="email"
            required
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            placeholder="colaborador@exemplo.com"
            className="flex-1 px-3 py-2 rounded-lg bg-zinc-950 border border-zinc-800 text-white placeholder-zinc-500 text-sm focus:outline-none focus:ring-2 focus:ring-emerald-500"
          />
          <button
            type="submit"
            disabled={actionLoading || !email.trim()}
            className="px-4 py-2 rounded-lg bg-emerald-600 hover:bg-emerald-500 text-white font-medium text-sm transition-colors disabled:opacity-50"
          >
            {actionLoading ? "Adicionando..." : "Adicionar Colaborador"}
          </button>
        </form>
      </div>

      {/* Members table */}
      <div className="rounded-2xl border border-zinc-800 bg-zinc-900/40 overflow-hidden">
        <div className="p-4 border-b border-zinc-800 font-semibold text-sm text-white">
          Membros Ativos ({members.length})
        </div>

        {loading ? (
          <div className="p-8 text-center text-zinc-500 text-sm">Carregando membros...</div>
        ) : members.length === 0 ? (
          <div className="p-8 text-center text-zinc-500 text-sm">Nenhum membro ativo encontrado.</div>
        ) : (
          <div className="divide-y divide-zinc-800">
            {members.map((m) => (
              <div key={m.userId} className="p-4 flex items-center justify-between gap-4">
                <div>
                  <p className="text-sm font-medium text-white">{m.name || m.email}</p>
                  <p className="text-xs text-zinc-400">{m.email}</p>
                </div>

                <div className="flex items-center gap-4">
                  <span
                    className={`px-2.5 py-0.5 rounded text-xs font-semibold ${
                      m.role === "OWNER"
                        ? "bg-purple-950 text-purple-300 border border-purple-800"
                        : "bg-blue-950 text-blue-300 border border-blue-800"
                    }`}
                  >
                    {m.role === "OWNER" ? "Proprietário" : "Colaborador"}
                  </span>

                  <button
                    onClick={() => handleDeactivate(m.userId)}
                    disabled={actionLoading}
                    className="text-xs text-red-400 hover:text-red-300 hover:underline disabled:opacity-50"
                  >
                    Desativar
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
