"use client";

import { useEffect, useState, useRef } from "react";
import { useParams } from "next/navigation";
import Image from "next/image";
import Swal from "sweetalert2";
import { createClient } from "@/lib/supabase/client";
import { getOrganization } from "@/lib/api/organizations";
import {
  Service,
  listServices,
  createService,
  updateService,
  updateServiceStatus,
  uploadServiceImage,
  formatPriceBRL,
  centsToRealsString,
  realsToCents,
} from "@/lib/api/services";
import { Card } from "@/components/ui/Card";
import { Button } from "@/components/ui/Button";
import { Badge } from "@/components/ui/Badge";
import { Plus, Scissors, Image as ImageIcon, Trash2, X } from "lucide-react";

export default function ServicesPage() {
  const params = useParams();
  const orgId = params.orgId as string;

  const [services, setServices] = useState<Service[]>([]);
  const [loading, setLoading] = useState(true);
  const [isOwner, setIsOwner] = useState(false);
  const [activeOnly, setActiveOnly] = useState(false);

  // Per-service status toggle loading: maps serviceId → true when in-flight
  const [togglingIds, setTogglingIds] = useState<Set<string>>(new Set());

  // Modal State
  const [isModalOpen, setIsModalOpen] = useState(false);
  const [editingService, setEditingService] = useState<Service | null>(null);
  const [formName, setFormName] = useState("");
  const [formDescription, setFormDescription] = useState("");
  const [formPrice, setFormPrice] = useState(""); // display value in reals (e.g. "50.00")
  const [formDuration, setFormDuration] = useState("");
  const [formImageFile, setFormImageFile] = useState<File | null>(null);
  const [imagePreviewUrl, setImagePreviewUrl] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const fileInputRef = useRef<HTMLInputElement>(null);

  async function loadData() {
    setLoading(true);
    try {
      const supabase = createClient();
      const {
        data: { session },
      } = await supabase.auth.getSession();
      if (!session?.access_token) return;

      const [orgData, servicesData] = await Promise.all([
        getOrganization(session.access_token, orgId),
        listServices(orgId, session.access_token, activeOnly),
      ]);

      setIsOwner(orgData.role === "OWNER");
      setServices(servicesData);
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro",
        text: err.message || "Erro ao carregar serviços",
      });
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    if (orgId) {
      loadData();
    }
  }, [orgId, activeOnly]);

  function handleOpenCreateModal() {
    setEditingService(null);
    setFormName("");
    setFormDescription("");
    setFormPrice("");
    setFormDuration("30");
    setFormImageFile(null);
    setImagePreviewUrl(null);
    setIsModalOpen(true);
  }

  function handleOpenEditModal(service: Service) {
    setEditingService(service);
    setFormName(service.name);
    setFormDescription(service.description || "");
    setFormPrice(centsToRealsString(service.priceCents));
    setFormDuration(service.durationMinutes.toString());
    setFormImageFile(null);
    setImagePreviewUrl(service.imageUrl || null);
    setIsModalOpen(true);
  }

  function handleCloseModal() {
    setIsModalOpen(false);
    setEditingService(null);
    setFormName("");
    setFormDescription("");
    setFormPrice("");
    setFormDuration("");
    setFormImageFile(null);
    setImagePreviewUrl(null);
  }

  function handleRemoveImage() {
    setFormImageFile(null);
    setImagePreviewUrl(null);
    if (fileInputRef.current) {
      fileInputRef.current.value = "";
    }
  }

  async function handleSubmitService(e: React.FormEvent) {
    e.preventDefault();
    if (!formName.trim() || !formPrice.trim() || !formDuration.trim()) {
      return;
    }

    const priceCents = realsToCents(formPrice);
    const durationMinutes = parseInt(formDuration, 10);

    if (isNaN(priceCents) || priceCents < 0) {
      Swal.fire({
        icon: "warning",
        title: "Preço inválido",
        text: "Informe um valor numérico válido e maior ou igual a zero.",
      });
      return;
    }

    if (isNaN(durationMinutes) || durationMinutes <= 0 || durationMinutes % 5 !== 0) {
      Swal.fire({
        icon: "warning",
        title: "Duração inválida",
        text: "A duração deve ser um número positivo e múltiplo de 5 minutos.",
      });
      return;
    }

    setSubmitting(true);
    try {
      const supabase = createClient();
      const {
        data: { session },
      } = await supabase.auth.getSession();
      if (!session?.access_token) return;

      const token = session.access_token;

      if (editingService) {
        // 1. Update basic service fields
        const updated = await updateService(
          orgId,
          editingService.id,
          {
            name: formName.trim(),
            description: formDescription.trim() || undefined,
            priceCents,
            durationMinutes,
          },
          token
        );

        // 2. Upload new image if selected
        if (formImageFile) {
          await uploadServiceImage(orgId, updated.id, formImageFile, token);
        }

        Swal.fire({
          icon: "success",
          title: "Serviço atualizado!",
          timer: 1500,
          showConfirmButton: false,
        });
      } else {
        // 1. Create service
        const created = await createService(
          orgId,
          {
            name: formName.trim(),
            description: formDescription.trim() || undefined,
            priceCents,
            durationMinutes,
          },
          token
        );

        // 2. Upload image if selected
        if (formImageFile) {
          await uploadServiceImage(orgId, created.id, formImageFile, token);
        }

        Swal.fire({
          icon: "success",
          title: "Serviço criado com sucesso!",
          timer: 1500,
          showConfirmButton: false,
        });
      }

      handleCloseModal();
      loadData();
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro ao salvar",
        text: err.message || "Ocorreu um erro ao processar a solicitação.",
      });
    } finally {
      setSubmitting(false);
    }
  }

  async function handleToggleStatus(service: Service) {
    const newStatus = !service.isActive;
    const actionText = newStatus ? "reativar" : "desativar";

    const result = await Swal.fire({
      title: `Deseja ${actionText} o serviço?`,
      text: newStatus
        ? "O serviço voltará a estar disponível para agendamento online."
        : "O serviço não poderá mais ser agendado por clientes até ser reativado.",
      icon: "question",
      showCancelButton: true,
      confirmButtonText: `Sim, ${actionText}`,
      cancelButtonText: "Cancelar",
    });

    if (!result.isConfirmed) return;

    setTogglingIds((prev) => new Set(prev).add(service.id));
    try {
      const supabase = createClient();
      const {
        data: { session },
      } = await supabase.auth.getSession();
      if (!session?.access_token) return;

      await updateServiceStatus(orgId, service.id, newStatus, session.access_token);

      setServices((prev) =>
        prev.map((s) => (s.id === service.id ? { ...s, isActive: newStatus } : s))
      );

      Swal.fire({
        icon: "success",
        title: `Serviço ${newStatus ? "reativado" : "desativado"}!`,
        timer: 1500,
        showConfirmButton: false,
      });
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro",
        text: err.message || "Erro ao alterar situação do serviço.",
      });
    } finally {
      setTogglingIds((prev) => {
        const next = new Set(prev);
        next.delete(service.id);
        return next;
      });
    }
  }

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4 pb-2 border-b border-[var(--line)]">
        <div>
          <h1 className="text-2xl sm:text-3xl font-extrabold tracking-tight text-[var(--ink)]">
            Catálogo de Serviços
          </h1>
          <p className="text-xs sm:text-sm text-[var(--muted)] mt-1">
            Gerencie os serviços oferecidos, durações e valores de atendimento.
          </p>
        </div>

        <div className="flex items-center gap-3">
          <label className="flex items-center gap-2 text-xs font-semibold text-[var(--muted)] bg-[var(--surface)] border border-[var(--line)] px-3 py-2 rounded-[6px] cursor-pointer hover:border-[var(--brand)] transition">
            <input
              type="checkbox"
              checked={activeOnly}
              onChange={(e) => setActiveOnly(e.target.checked)}
              className="rounded border-[var(--line)] text-[var(--brand)] focus:ring-[var(--accent)]"
            />
            <span>Somente ativos</span>
          </label>

          {isOwner && (
            <Button variant="primary" size="md" onClick={handleOpenCreateModal}>
              <Plus size={16} strokeWidth={1.8} />
              <span>Novo Serviço</span>
            </Button>
          )}
        </div>
      </div>

      {/* Services Grid */}
      {loading ? (
        <div className="py-20 flex flex-col items-center justify-center space-y-3">
          <div className="w-8 h-8 rounded-full border-2 border-[var(--brand)] border-t-transparent animate-spin" />
          <span className="text-xs text-[var(--muted)] font-medium">Carregando serviços...</span>
        </div>
      ) : services.length === 0 ? (
        <Card className="text-center py-16">
          <div className="w-12 h-12 rounded-full bg-[var(--brand-soft)] text-[var(--brand)] flex items-center justify-center mx-auto mb-3">
            <Scissors size={24} strokeWidth={1.8} />
          </div>
          <h3 className="text-base font-bold text-[var(--ink)] mb-1">Nenhum serviço cadastrado</h3>
          <p className="text-xs text-[var(--muted)] max-w-sm mx-auto mb-4">
            {activeOnly
              ? "Nenhum serviço ativo encontrado. Tente desmarcar o filtro de ativos."
              : "Comece cadastrando os cortes, barbas ou tratamentos oferecidos pelo seu negócio."}
          </p>
          {isOwner && (
            <Button variant="primary" size="sm" onClick={handleOpenCreateModal}>
              Cadastrar Primeiro Serviço
            </Button>
          )}
        </Card>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
          {services.map((service) => {
            const isToggling = togglingIds.has(service.id);
            return (
              <Card
                key={service.id}
                className="flex flex-col justify-between hover:border-[var(--brand)] transition-all"
              >
                <div>
                  <div className="flex items-start justify-between gap-3 mb-3">
                    <div className="w-20 aspect-[4/3] rounded-[8px] bg-[var(--brand-soft)] overflow-hidden shrink-0 relative border border-[var(--line)]">
                      {service.imageUrl ? (
                        <Image
                          src={service.imageUrl}
                          alt={service.name}
                          fill
                          className="object-cover"
                        />
                      ) : (
                        <div className="w-full h-full flex items-center justify-center text-[var(--brand)]">
                          <Scissors size={20} strokeWidth={1.8} />
                        </div>
                      )}
                    </div>

                    <Badge variant={service.isActive ? "ok" : "idle"}>
                      {service.isActive ? "Ativo" : "Inativo"}
                    </Badge>
                  </div>

                  <h3 className="text-base font-bold text-[var(--ink)] mb-1 leading-snug">
                    {service.name}
                  </h3>
                  {service.description && (
                    <p className="text-xs text-[var(--muted)] line-clamp-2 mb-3">
                      {service.description}
                    </p>
                  )}

                  <div className="flex items-center gap-3 text-xs mt-3 mb-4">
                    <span className="font-bold text-sm text-[var(--ink)] tabular-nums">
                      {formatPriceBRL(service.priceCents)}
                    </span>
                    <span className="text-[var(--muted)]">·</span>
                    <span className="font-semibold text-[var(--muted)]">
                      {service.durationMinutes} min
                    </span>
                  </div>
                </div>

                {isOwner && (
                  <div className="pt-3 border-t border-[var(--line)] flex items-center justify-between gap-2">
                    <Button
                      variant="ghost"
                      size="sm"
                      onClick={() => handleOpenEditModal(service)}
                      disabled={isToggling}
                    >
                      Editar
                    </Button>
                    <Button
                      variant={service.isActive ? "danger" : "secondary"}
                      size="sm"
                      onClick={() => handleToggleStatus(service)}
                      disabled={isToggling}
                    >
                      {isToggling ? "Aguarde..." : service.isActive ? "Desativar" : "Reativar"}
                    </Button>
                  </div>
                )}
              </Card>
            );
          })}
        </div>
      )}

      {/* Modal Form */}
      {isModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 backdrop-blur-xs p-4 animate-in fade-in duration-150">
          <Card className="w-full max-w-lg p-6 space-y-4 max-h-[90vh] overflow-y-auto shadow-2xl relative">
            <button
              type="button"
              onClick={handleCloseModal}
              className="absolute top-5 right-5 p-1 rounded-[6px] text-[var(--muted)] hover:text-[var(--ink)] hover:bg-[var(--brand-soft)] transition cursor-pointer"
            >
              <X size={18} strokeWidth={1.8} />
            </button>

            <h2 className="text-lg font-bold text-[var(--ink)] tracking-tight">
              {editingService ? "Editar Serviço" : "Novo Serviço"}
            </h2>

            <form onSubmit={handleSubmitService} className="space-y-4">
              <div>
                <label className="block text-xs font-semibold text-[var(--muted)] mb-1">
                  Nome do serviço *
                </label>
                <input
                  type="text"
                  required
                  value={formName}
                  onChange={(e) => setFormName(e.target.value)}
                  placeholder="Ex: Corte de Cabelo Degradê"
                  className="w-full bg-[var(--surface)] border border-[var(--line)] rounded-[6px] px-3 py-2 text-sm text-[var(--ink)] placeholder:text-[var(--muted)] focus-visible:outline-2 focus-visible:outline-[var(--accent)]"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold text-[var(--muted)] mb-1">
                  Descrição (opcional)
                </label>
                <textarea
                  rows={2}
                  value={formDescription}
                  onChange={(e) => setFormDescription(e.target.value)}
                  placeholder="Detalhes ou observações sobre o serviço"
                  className="w-full bg-[var(--surface)] border border-[var(--line)] rounded-[6px] px-3 py-2 text-sm text-[var(--ink)] placeholder:text-[var(--muted)] focus-visible:outline-2 focus-visible:outline-[var(--accent)]"
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-semibold text-[var(--muted)] mb-1">
                    Preço (R$) *
                  </label>
                  <input
                    type="number"
                    step="0.01"
                    min="0"
                    required
                    value={formPrice}
                    onChange={(e) => setFormPrice(e.target.value)}
                    placeholder="0.00"
                    className="w-full bg-[var(--surface)] border border-[var(--line)] rounded-[6px] px-3 py-2 text-sm text-[var(--ink)] placeholder:text-[var(--muted)] focus-visible:outline-2 focus-visible:outline-[var(--accent)] tabular-nums"
                  />
                </div>
                <div>
                  <label className="block text-xs font-semibold text-[var(--muted)] mb-1">
                    Duração (minutos) * <span className="text-[var(--muted)] font-normal text-[11px]">(múltiplo de 5)</span>
                  </label>
                  <input
                    type="number"
                    min="5"
                    step="5"
                    required
                    value={formDuration}
                    onChange={(e) => setFormDuration(e.target.value)}
                    placeholder="30"
                    className="w-full bg-[var(--surface)] border border-[var(--line)] rounded-[6px] px-3 py-2 text-sm text-[var(--ink)] placeholder:text-[var(--muted)] focus-visible:outline-2 focus-visible:outline-[var(--accent)] tabular-nums"
                  />
                </div>
              </div>

              {/* Image upload with preview & remove */}
              <div>
                <label className="block text-xs font-semibold text-[var(--muted)] mb-1">
                  Imagem de capa do serviço
                </label>
                <p className="text-[11px] text-[var(--muted)] mb-2">
                  Dimensão recomendada: <strong>1200 × 900 px (4:3)</strong>. JPEG, PNG ou WebP até 2 MB.
                </p>

                {imagePreviewUrl ? (
                  <div className="flex items-center gap-3 p-3 bg-[var(--bg)] border border-[var(--line)] rounded-[8px]">
                    <div className="w-24 aspect-[4/3] rounded-[6px] overflow-hidden relative border border-[var(--line)] shrink-0 bg-black/5">
                      <Image
                        src={imagePreviewUrl}
                        alt="Prévia do serviço"
                        fill
                        className="object-cover"
                      />
                    </div>
                    <div className="flex-1 min-w-0">
                      <p className="text-xs font-medium text-[var(--ink)] truncate">
                        {formImageFile ? formImageFile.name : "Imagem atual do serviço"}
                      </p>
                      <button
                        type="button"
                        onClick={handleRemoveImage}
                        className="mt-1 text-xs text-[var(--bad)] hover:underline inline-flex items-center gap-1 cursor-pointer"
                      >
                        <Trash2 size={12} strokeWidth={1.8} />
                        <span>Remover imagem</span>
                      </button>
                    </div>
                  </div>
                ) : (
                  <div className="border border-dashed border-[var(--line)] rounded-[8px] p-4 text-center hover:border-[var(--brand)] transition bg-[var(--bg)]/50">
                    <input
                      ref={fileInputRef}
                      type="file"
                      id="serviceImageInput"
                      accept="image/jpeg,image/png,image/webp"
                      onChange={(e) => {
                        if (e.target.files && e.target.files[0]) {
                          const file = e.target.files[0];
                          setFormImageFile(file);
                          setImagePreviewUrl(URL.createObjectURL(file));
                        }
                      }}
                      className="hidden"
                    />
                    <label
                      htmlFor="serviceImageInput"
                      className="cursor-pointer flex flex-col items-center justify-center gap-1.5"
                    >
                      <ImageIcon size={22} strokeWidth={1.8} className="text-[var(--muted)]" />
                      <span className="text-xs font-semibold text-[var(--brand-text)] hover:underline">
                        Clique para selecionar uma imagem
                      </span>
                      <span className="text-[11px] text-[var(--muted)]">Proporção 4:3 (ex: 1200 × 900 px) até 2MB</span>
                    </label>
                  </div>
                )}
              </div>

              <div className="pt-4 border-t border-[var(--line)] flex justify-end gap-2">
                <Button
                  type="button"
                  variant="ghost"
                  onClick={handleCloseModal}
                  disabled={submitting}
                >
                  Cancelar
                </Button>
                <Button
                  type="submit"
                  variant="primary"
                  isLoading={submitting}
                >
                  Salvar Serviço
                </Button>
              </div>
            </form>
          </Card>
        </div>
      )}
    </div>
  );
}


