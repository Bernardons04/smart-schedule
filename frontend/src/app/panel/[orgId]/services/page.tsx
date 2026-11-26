"use client";

import { useEffect, useState } from "react";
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
  const [submitting, setSubmitting] = useState(false);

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
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#10b981",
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
    setIsModalOpen(true);
  }

  function handleOpenEditModal(service: Service) {
    setEditingService(service);
    setFormName(service.name);
    setFormDescription(service.description || "");
    // Convert cents to reals for the input display
    setFormPrice(centsToRealsString(service.priceCents));
    setFormDuration(service.durationMinutes.toString());
    setFormImageFile(null);
    setIsModalOpen(true);
  }

  function handleCloseModal() {
    setIsModalOpen(false);
    setEditingService(null);
    setFormImageFile(null);
  }

  async function handleSubmitService(e: React.FormEvent) {
    e.preventDefault();
    if (!formName.trim()) {
      Swal.fire({
        icon: "warning",
        title: "Atenção",
        text: "O nome do serviço é obrigatório",
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#10b981",
      });
      return;
    }

    const priceCents = realsToCents(formPrice);
    if (isNaN(priceCents) || priceCents < 0) {
      Swal.fire({
        icon: "warning",
        title: "Atenção",
        text: "Preço inválido",
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#10b981",
      });
      return;
    }

    const durationNum = parseInt(formDuration, 10);
    if (isNaN(durationNum) || durationNum <= 0) {
      Swal.fire({
        icon: "warning",
        title: "Atenção",
        text: "Duração deve ser maior que 0 minutos",
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#10b981",
      });
      return;
    }

    // Duração deve ser múltiplo de 5 (validação espelhada do backend)
    if (durationNum % 5 !== 0) {
      Swal.fire({
        icon: "warning",
        title: "Duração inválida",
        text: "A duração deve ser um múltiplo de 5 minutos (ex: 15, 30, 45, 60).",
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#10b981",
      });
      return;
    }

    setSubmitting(true);
    const supabase = createClient();
    const {
      data: { session },
    } = await supabase.auth.getSession();
    const token = session?.access_token;

    if (!token) {
      setSubmitting(false);
      return;
    }

    try {
      let savedService: Service;
      if (editingService) {
        savedService = await updateService(
          orgId,
          editingService.id,
          {
            name: formName.trim(),
            description: formDescription.trim() || undefined,
            priceCents,
            durationMinutes: durationNum,
          },
          token
        );
      } else {
        savedService = await createService(
          orgId,
          {
            name: formName.trim(),
            description: formDescription.trim() || undefined,
            priceCents,
            durationMinutes: durationNum,
          },
          token
        );
      }

      // Upload de imagem independente — falha não reverte o serviço salvo
      if (formImageFile) {
        try {
          await uploadServiceImage(orgId, savedService.id, formImageFile, token);
        } catch (uploadErr: any) {
          Swal.fire({
            icon: "warning",
            title: "Serviço salvo com ressalva",
            text: `Os dados do serviço foram salvos, mas a imagem falhou: ${uploadErr.message || "Erro no upload"}.`,
            background: "#18181b",
            color: "#fff",
            confirmButtonColor: "#10b981",
          });
          handleCloseModal();
          loadData();
          return;
        }
      }

      Swal.fire({
        icon: "success",
        title: "Sucesso!",
        text: editingService ? "Serviço atualizado com sucesso!" : "Serviço criado com sucesso!",
        timer: 1800,
        showConfirmButton: false,
        background: "#18181b",
        color: "#fff",
      });

      handleCloseModal();
      loadData();
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro ao salvar",
        text: err.message || "Ocorreu um erro ao salvar o serviço",
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#10b981",
      });
    } finally {
      setSubmitting(false);
    }
  }

  async function handleToggleStatus(service: Service) {
    // Prevent concurrent toggle calls for the same service
    if (togglingIds.has(service.id)) return;

    const action = service.isActive ? "desativar" : "ativar";
    const result = await Swal.fire({
      title: `Deseja ${action} o serviço?`,
      text: service.isActive
        ? "Serviços inativos não poderão ser agendados e desativam profissionais que dependerem exclusivamente dele."
        : "O serviço voltará a estar disponível para a organização.",
      icon: "question",
      showCancelButton: true,
      confirmButtonText: `Sim, ${action}`,
      cancelButtonText: "Cancelar",
      background: "#18181b",
      color: "#fff",
      confirmButtonColor: service.isActive ? "#ef4444" : "#10b981",
      cancelButtonColor: "#3f3f46",
    });

    if (!result.isConfirmed) return;

    // Mark this service as in-flight
    setTogglingIds((prev) => new Set(prev).add(service.id));
    try {
      const supabase = createClient();
      const {
        data: { session },
      } = await supabase.auth.getSession();
      if (!session?.access_token) return;

      await updateServiceStatus(orgId, service.id, !service.isActive, session.access_token);
      Swal.fire({
        icon: "success",
        title: "Status atualizado!",
        timer: 1500,
        showConfirmButton: false,
        background: "#18181b",
        color: "#fff",
      });
      loadData();
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro",
        text: err.message || "Erro ao atualizar status",
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#10b981",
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
    <div className="max-w-5xl mx-auto space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-white mb-1">Catálogo de Serviços</h1>
          <p className="text-sm text-zinc-400">
            Gerencie os serviços oferecidos e seus respectivos valores e durações.
          </p>
        </div>

        <div className="flex items-center gap-3">
          <label className="flex items-center gap-2 text-xs text-zinc-400 bg-zinc-900 border border-zinc-800 px-3 py-2 rounded-lg cursor-pointer">
            <input
              type="checkbox"
              checked={activeOnly}
              onChange={(e) => setActiveOnly(e.target.checked)}
              className="rounded bg-zinc-800 border-zinc-700 text-emerald-500 focus:ring-emerald-500"
            />
            Somente ativos
          </label>

          {isOwner && (
            <button
              onClick={handleOpenCreateModal}
              className="px-4 py-2 bg-emerald-600 hover:bg-emerald-500 text-white rounded-lg text-sm font-medium transition-colors"
            >
              + Novo Serviço
            </button>
          )}
        </div>
      </div>

      {loading ? (
        <div className="p-8 text-center text-zinc-500">Carregando serviços...</div>
      ) : services.length === 0 ? (
        <div className="p-12 text-center rounded-2xl border border-zinc-800 bg-zinc-900/40">
          <p className="text-zinc-400 text-sm mb-2">Nenhum serviço cadastrado.</p>
          {isOwner && (
            <button
              onClick={handleOpenCreateModal}
              className="text-xs text-emerald-400 hover:underline"
            >
              Clique aqui para criar o primeiro serviço
            </button>
          )}
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
          {services.map((service) => {
            const isToggling = togglingIds.has(service.id);
            return (
              <div
                key={service.id}
                className={`p-5 rounded-xl border flex flex-col justify-between transition-colors ${
                  service.isActive
                    ? "bg-zinc-900/50 border-zinc-800"
                    : "bg-zinc-950/40 border-zinc-800/50 opacity-75"
                }`}
              >
                <div>
                  <div className="flex items-start justify-between gap-2 mb-3">
                    <div className="w-12 h-12 rounded-lg bg-zinc-800 overflow-hidden flex-shrink-0 relative border border-zinc-700">
                      {service.imageUrl ? (
                        <Image
                          src={service.imageUrl}
                          alt={service.name}
                          fill
                          className="object-cover"
                        />
                      ) : (
                        <div className="w-full h-full flex items-center justify-center text-zinc-500 text-xs font-mono">
                          SEM FOTO
                        </div>
                      )}
                    </div>
                    <span
                      className={`px-2 py-0.5 rounded-full text-[10px] font-semibold border ${
                        service.isActive
                          ? "bg-emerald-950 text-emerald-400 border-emerald-800"
                          : "bg-zinc-800 text-zinc-400 border-zinc-700"
                      }`}
                    >
                      {service.isActive ? "Ativo" : "Inativo"}
                    </span>
                  </div>

                  <h3 className="text-base font-semibold text-white mb-1">{service.name}</h3>
                  {service.description && (
                    <p className="text-xs text-zinc-400 line-clamp-2 mb-3">
                      {service.description}
                    </p>
                  )}

                  <div className="flex items-center gap-4 text-xs text-zinc-300 mt-2 mb-4">
                    <div className="bg-zinc-800/80 px-2 py-1 rounded border border-zinc-700/50">
                      {formatPriceBRL(service.priceCents)}
                    </div>
                    <div className="bg-zinc-800/80 px-2 py-1 rounded border border-zinc-700/50">
                      {service.durationMinutes} min
                    </div>
                  </div>
                </div>

                {isOwner && (
                  <div className="pt-3 border-t border-zinc-800 flex items-center justify-between gap-2">
                    <button
                      onClick={() => handleOpenEditModal(service)}
                      disabled={isToggling}
                      className="text-xs text-zinc-400 hover:text-white transition-colors disabled:opacity-40"
                    >
                      Editar
                    </button>
                    <button
                      onClick={() => handleToggleStatus(service)}
                      disabled={isToggling}
                      className={`text-xs transition-colors disabled:opacity-40 disabled:cursor-not-allowed ${
                        service.isActive
                          ? "text-red-400 hover:text-red-300"
                          : "text-emerald-400 hover:text-emerald-300"
                      }`}
                    >
                      {isToggling
                        ? "Aguarde..."
                        : service.isActive
                        ? "Desativar"
                        : "Reativar"}
                    </button>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}

      {/* Modal Form */}
      {isModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4">
          <div className="bg-zinc-900 border border-zinc-800 rounded-2xl w-full max-w-lg p-6 space-y-4">
            <h2 className="text-lg font-bold text-white">
              {editingService ? "Editar Serviço" : "Novo Serviço"}
            </h2>

            <form onSubmit={handleSubmitService} className="space-y-4">
              <div>
                <label className="block text-xs font-medium text-zinc-400 mb-1">
                  Nome do serviço *
                </label>
                <input
                  type="text"
                  required
                  value={formName}
                  onChange={(e) => setFormName(e.target.value)}
                  placeholder="Ex: Corte de Cabelo Degradê"
                  className="w-full bg-zinc-800 border border-zinc-700 rounded-lg px-3 py-2 text-sm text-white placeholder-zinc-500 focus:outline-none focus:border-emerald-500"
                />
              </div>

              <div>
                <label className="block text-xs font-medium text-zinc-400 mb-1">
                  Descrição (opcional)
                </label>
                <textarea
                  rows={2}
                  value={formDescription}
                  onChange={(e) => setFormDescription(e.target.value)}
                  placeholder="Detalhes ou observações sobre o serviço"
                  className="w-full bg-zinc-800 border border-zinc-700 rounded-lg px-3 py-2 text-sm text-white placeholder-zinc-500 focus:outline-none focus:border-emerald-500"
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-zinc-400 mb-1">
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
                    className="w-full bg-zinc-800 border border-zinc-700 rounded-lg px-3 py-2 text-sm text-white placeholder-zinc-500 focus:outline-none focus:border-emerald-500"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-zinc-400 mb-1">
                    Duração (minutos) * <span className="text-zinc-500 font-normal">múltiplo de 5</span>
                  </label>
                  <input
                    type="number"
                    min="5"
                    step="5"
                    required
                    value={formDuration}
                    onChange={(e) => setFormDuration(e.target.value)}
                    placeholder="30"
                    className="w-full bg-zinc-800 border border-zinc-700 rounded-lg px-3 py-2 text-sm text-white placeholder-zinc-500 focus:outline-none focus:border-emerald-500"
                  />
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-zinc-400 mb-1">
                  Imagem de capa (JPEG, PNG ou WEBP - máx 2MB)
                </label>
                <input
                  type="file"
                  accept="image/jpeg,image/png,image/webp"
                  onChange={(e) => {
                    if (e.target.files && e.target.files[0]) {
                      setFormImageFile(e.target.files[0]);
                    }
                  }}
                  className="w-full text-xs text-zinc-400 file:mr-3 file:py-1.5 file:px-3 file:rounded-md file:border-0 file:text-xs file:font-semibold file:bg-zinc-800 file:text-zinc-200 hover:file:bg-zinc-700 cursor-pointer"
                />
              </div>

              <div className="pt-3 border-t border-zinc-800 flex justify-end gap-2">
                <button
                  type="button"
                  onClick={handleCloseModal}
                  disabled={submitting}
                  className="px-4 py-2 rounded-lg text-sm font-medium text-zinc-400 hover:text-white hover:bg-zinc-800 transition-colors"
                >
                  Cancelar
                </button>
                <button
                  type="submit"
                  disabled={submitting}
                  className="px-4 py-2 bg-emerald-600 hover:bg-emerald-500 text-white rounded-lg text-sm font-medium transition-colors disabled:opacity-50"
                >
                  {submitting ? "Salvando..." : "Salvar Serviço"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
