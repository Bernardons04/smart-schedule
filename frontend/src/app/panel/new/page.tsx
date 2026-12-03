"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";
import { createClient } from "@/lib/supabase/client";
import { createOrganization } from "@/lib/api/organizations";
import { Card } from "@/components/ui/Card";
import { Button } from "@/components/ui/Button";
import { Input } from "@/components/ui/Input";
import { Building2 } from "lucide-react";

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
      const {
        data: { session },
      } = await supabase.auth.getSession();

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
    <div className="flex-1 flex items-center justify-center p-4 sm:p-6 min-h-[80vh]">
      <Card className="w-full max-w-lg p-6 sm:p-8">
        <div className="flex items-center gap-2.5 mb-2">
          <div className="w-9 h-9 rounded-[8px] bg-[var(--brand-soft)] text-[var(--brand)] flex items-center justify-center">
            <Building2 size={20} strokeWidth={1.8} />
          </div>
          <h1 className="text-xl sm:text-2xl font-extrabold text-[var(--ink)] tracking-tight">
            Criar Organização
          </h1>
        </div>
        <p className="text-xs sm:text-sm text-[var(--muted)] mb-6">
          Cadastre seu estabelecimento ou negócio para começar a gerenciar sua agenda.
        </p>

        {error && (
          <div className="p-3 mb-4 rounded-[6px] bg-red-50 border border-red-200 text-[var(--bad)] text-xs">
            {error}
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <Input
            id="orgName"
            label="Nome do Estabelecimento *"
            type="text"
            required
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="Ex: Barbearia Dan 1997"
          />

          <div>
            <label className="block text-xs font-semibold text-[var(--muted)] mb-1">
              Prévia do Link Público (Slug)
            </label>
            <div className="px-3 py-2 rounded-[6px] bg-[var(--bg)] border border-[var(--line)] text-[var(--muted)] text-xs font-mono flex items-center gap-1 select-all">
              <span>smartschedule.com/schedule/</span>
              <span className="text-[var(--brand-text)] font-bold">
                {previewSlug || "nome-do-negocio"}
              </span>
            </div>
          </div>

          <Input
            id="contactPhone"
            label="Telefone / WhatsApp de Contato"
            type="text"
            value={contactPhone}
            onChange={(e) => setContactPhone(e.target.value)}
            placeholder="+55 11 99999-8888"
          />

          <Input
            id="addressText"
            label="Endereço Físico"
            type="text"
            value={addressText}
            onChange={(e) => setAddressText(e.target.value)}
            placeholder="Rua das Flores, 123 - Centro"
          />

          <Button
            type="submit"
            variant="primary"
            isLoading={loading}
            disabled={!name.trim()}
            className="w-full mt-2"
            size="lg"
          >
            {loading ? "Criando organização..." : "Criar Organização"}
          </Button>
        </form>
      </Card>
    </div>
  );
}
