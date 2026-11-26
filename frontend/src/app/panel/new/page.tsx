"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";
import { createClient } from "@/lib/supabase/client";
import { createOrganization } from "@/lib/api/organizations";

export default function NewOrganizationPage() {
  const router = useRouter();
  const [name, setName] = useState("");
  const [contactPhone, setContactPhone] = useState("");
  const [addressText, setAddressText] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const previewSlug = name
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9]/g, "-")
    .replace(/-+/g, "-")
    .replace(/^-|-$/g, "")
    .slice(0, 85);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setLoading(true);
    setError(null);

    try {
      const supabase = createClient();
      const { data: { session } } = await supabase.auth.getSession();

      if (!session?.access_token) {
        router.push("/login");
        return;
      }

      const org = await createOrganization(session.access_token, {
        name,
        contactPhone: contactPhone.trim() || undefined,
        addressText: addressText.trim() || undefined,
      });

      router.push(`/panel/${org.id}`);
    } catch (err: any) {
      setError(err.message || "Erro ao criar organização");
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="flex-1 flex items-center justify-center p-6">
      <div className="w-full max-w-lg p-8 rounded-2xl border border-zinc-800 bg-zinc-900/60 shadow-xl">
        <h1 className="text-2xl font-bold text-white mb-2">Criar Organização</h1>
        <p className="text-sm text-zinc-400 mb-6">
          Cadastre seu estabelecimento ou negócio para começar a gerenciar sua agenda.
        </p>

        {error && (
          <div className="p-3 mb-4 rounded-lg bg-red-950/50 border border-red-800 text-red-200 text-sm">
            {error}
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="block text-sm font-medium text-zinc-300 mb-1">
              Nome do Estabelecimento *
            </label>
            <input
              type="text"
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Ex: Barbearia Elite"
              className="w-full px-3 py-2 rounded-lg bg-zinc-950 border border-zinc-800 text-white placeholder-zinc-500 focus:outline-none focus:ring-2 focus:ring-emerald-500"
            />
          </div>

          <div>
            <label className="block text-sm font-medium text-zinc-400 mb-1">
              Prévia do Link Público (Slug)
            </label>
            <div className="px-3 py-2 rounded-lg bg-zinc-950/70 border border-zinc-800/80 text-zinc-400 text-sm font-mono flex items-center gap-1">
              <span className="text-zinc-600">smartschedule.com/empresa/</span>
              <span className="text-emerald-400 font-semibold">{previewSlug || "nome-da-empresa"}</span>
            </div>
          </div>

          <div>
            <label className="block text-sm font-medium text-zinc-300 mb-1">
              Telefone de Contato
            </label>
            <input
              type="text"
              value={contactPhone}
              onChange={(e) => setContactPhone(e.target.value)}
              placeholder="+55 11 99999-8888"
              className="w-full px-3 py-2 rounded-lg bg-zinc-950 border border-zinc-800 text-white placeholder-zinc-500 focus:outline-none focus:ring-2 focus:ring-emerald-500"
            />
          </div>

          <div>
            <label className="block text-sm font-medium text-zinc-300 mb-1">
              Endereço Físico
            </label>
            <input
              type="text"
              value={addressText}
              onChange={(e) => setAddressText(e.target.value)}
              placeholder="Av. Paulista, 1000 - São Paulo, SP"
              className="w-full px-3 py-2 rounded-lg bg-zinc-950 border border-zinc-800 text-white placeholder-zinc-500 focus:outline-none focus:ring-2 focus:ring-emerald-500"
            />
          </div>

          <button
            type="submit"
            disabled={loading || !name.trim()}
            className="w-full mt-4 py-2.5 rounded-lg bg-emerald-600 hover:bg-emerald-500 text-white font-medium text-sm transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
          >
            {loading ? "Criando organização..." : "Criar Organização"}
          </button>
        </form>
      </div>
    </div>
  );
}
