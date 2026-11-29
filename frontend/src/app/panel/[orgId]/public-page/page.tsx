"use client";

import { useEffect, useState, useRef } from "react";
import { useParams, useRouter } from "next/navigation";
import Image from "next/image";
import Link from "next/link";
import Swal from "sweetalert2";
import {
  ExternalLink,
  Upload,
  Palette,
  Sun,
  Moon,
  Save,
  CheckCircle2,
  AlertTriangle,
  RotateCcw,
  Sparkles,
} from "lucide-react";
import { BannerFocusEditor } from "@/components/panel/BannerFocusEditor";
import { createClient } from "@/lib/supabase/client";
import {
  getOrganization,
  updateOrganization,
  uploadOrganizationLogo,
  uploadOrganizationCover,
  Organization,
} from "@/lib/api/organizations";
import { getContrastTextColor } from "@/lib/colorUtils";

const PRESET_COLORS = [
  { name: "Petróleo", hex: "#0F5257" },
  { name: "Azul Real", hex: "#2F6BFF" },
  { name: "Terracota", hex: "#C2410C" },
  { name: "Violeta", hex: "#7C3AED" },
  { name: "Esmeralda", hex: "#059669" },
  { name: "Dourado", hex: "#D97706" },
  { name: "Rosa Moderno", hex: "#DB2777" },
  { name: "Carvão", hex: "#1F2937" },
];

export default function PublicPageSettings() {
  const params = useParams();
  const router = useRouter();
  const orgId = params.orgId as string;

  const [org, setOrg] = useState<Organization | null>(null);
  const [token, setToken] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);

  // Form / preview state
  const [primaryColor, setPrimaryColor] = useState<string>("#0F5257");
  const [themeMode, setThemeMode] = useState<"light" | "dark">("dark");
  const [logoPreview, setLogoPreview] = useState<string | null>(null);
  const [coverPreview, setCoverPreview] = useState<string | null>(null);

  // Upload state
  const [uploadingLogo, setUploadingLogo] = useState(false);
  const [uploadingCover, setUploadingCover] = useState(false);
  const [bannerEditorFile, setBannerEditorFile] = useState<File | null>(null);
  const logoInputRef = useRef<HTMLInputElement>(null);
  const coverInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    async function loadData() {
      try {
        setLoading(true);
        const supabase = createClient();
        const {
          data: { session },
        } = await supabase.auth.getSession();

        if (!session?.access_token) {
          router.push("/login");
          return;
        }

        setToken(session.access_token);
        const orgData = await getOrganization(session.access_token, orgId);
        setOrg(orgData);

        if (orgData.role !== "OWNER") {
          // Collaborators cannot access this page
          return;
        }

        setPrimaryColor(orgData.primaryColor || "#0F5257");
        const rawTheme = orgData.themeMode ? orgData.themeMode.toLowerCase() : "";
        setThemeMode(rawTheme === "light" || rawTheme === "dark" ? (rawTheme as "light" | "dark") : "dark");
        setLogoPreview(orgData.logoUrl || null);
        setCoverPreview(orgData.coverUrl || null);
      } catch (err: any) {
        Swal.fire({
          icon: "error",
          title: "Erro",
          text: err.message || "Erro ao carregar organização",
        });
      } finally {
        setLoading(false);
      }
    }
    if (orgId) {
      loadData();
    }
  }, [orgId, router]);

  async function handleLogoUpload(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file || !token) return;

    if (file.size > 2 * 1024 * 1024) {
      Swal.fire({
        icon: "warning",
        title: "Arquivo muito grande",
        text: "A imagem do logo deve ter no máximo 2 MB.",
      });
      return;
    }

    try {
      setUploadingLogo(true);
      const updated = await uploadOrganizationLogo(token, orgId, file);
      setOrg(updated);
      setLogoPreview(updated.logoUrl || null);
      Swal.fire({
        icon: "success",
        title: "Logo atualizado!",
        timer: 1800,
        showConfirmButton: false,
      });
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro no upload",
        text: err.message || "Falha ao enviar logo",
      });
    } finally {
      setUploadingLogo(false);
    }
  }

  async function handleCoverFileSelected(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file || !token) return;

    if (file.size > 2 * 1024 * 1024) {
      Swal.fire({
        icon: "warning",
        title: "Arquivo muito grande",
        text: "A imagem de capa original deve ter no máximo 2 MB.",
      });
      return;
    }

    setBannerEditorFile(file);
    if (coverInputRef.current) {
      coverInputRef.current.value = "";
    }
  }

  async function handleConfirmCroppedBanner(croppedBlob: Blob) {
    if (!token) return;

    const mimeType = croppedBlob.type || "image/webp";
    const extension = mimeType.includes("jpeg") || mimeType.includes("jpg") ? "jpg" : "webp";
    const file = new File([croppedBlob], `banner.${extension}`, {
      type: mimeType,
    });

    try {
      setUploadingCover(true);
      setBannerEditorFile(null);
      const updated = await uploadOrganizationCover(token, orgId, file);
      setOrg(updated);
      setCoverPreview(updated.coverUrl || null);
      Swal.fire({
        icon: "success",
        title: "Banner atualizado!",
        text: "O novo enquadramento foi gerado e salvo com sucesso.",
        timer: 1800,
        showConfirmButton: false,
      });
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro no upload",
        text: err.message || "Falha ao enviar capa",
      });
    } finally {
      setUploadingCover(false);
    }
  }

  async function handleSaveBranding() {
    if (!token) return;

    try {
      setSaving(true);
      const updated = await updateOrganization(token, orgId, {
        primaryColor,
        themeMode,
      });
      setOrg(updated);
      Swal.fire({
        icon: "success",
        title: "Alterações salvas!",
        text: "A identidade visual da sua página pública foi atualizada com sucesso.",
        timer: 2000,
        showConfirmButton: false,
      });
    } catch (err: any) {
      Swal.fire({
        icon: "error",
        title: "Erro ao salvar",
        text: err.message || "Não foi possível salvar a identidade visual.",
      });
    } finally {
      setSaving(false);
    }
  }

  const contrastColor = getContrastTextColor(primaryColor);

  if (loading) {
    return (
      <div className="p-8 text-center text-sm text-[var(--muted)]">
        Carregando configurações da página pública...
      </div>
    );
  }

  if (!org || org.role !== "OWNER") {
    return (
      <div className="p-8 max-w-xl mx-auto text-center space-y-4">
        <div className="w-12 h-12 rounded-full bg-amber-500/10 text-amber-500 mx-auto flex items-center justify-center">
          <AlertTriangle size={24} />
        </div>
        <h2 className="text-lg font-bold text-[var(--ink)]">Acesso Restrito</h2>
        <p className="text-sm text-[var(--muted)]">
          Apenas proprietários (OWNER) da organização podem personalizar a identidade visual da página pública.
        </p>
      </div>
    );
  }

  const publicUrl = `/empresa/${org.slug}`;

  return (
    <div className="max-w-5xl mx-auto space-y-8 pb-16">
      {/* Page Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-b border-[var(--line)] pb-5">
        <div>
          <h1 className="text-xl sm:text-2xl font-extrabold text-[var(--ink)] tracking-tight">
            Página Pública
          </h1>
          <p className="text-xs sm:text-sm text-[var(--muted)] mt-1">
            Personalize a identidade visual, imagens e tema exibidos aos seus clientes no agendamento.
          </p>
        </div>

        <div className="flex items-center gap-3">
          <Link
            href={publicUrl}
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-[8px] border border-[var(--line)] bg-[var(--surface)] hover:bg-white text-xs font-semibold text-[var(--ink)] shadow-xs transition"
          >
            <span>Ver página pública</span>
            <ExternalLink size={14} />
          </Link>

          <button
            onClick={handleSaveBranding}
            disabled={saving}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-[8px] bg-[var(--accent)] hover:opacity-90 disabled:opacity-50 text-xs font-bold text-white shadow-xs transition cursor-pointer"
          >
            <Save size={15} />
            <span>{saving ? "Salvando..." : "Salvar alterações"}</span>
          </button>
        </div>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        {/* Controls Column (7 cols) */}
        <div className="lg:col-span-7 space-y-6">
          {/* Card 1: Cores e Tema */}
          <div className="bg-[var(--surface)] border border-[var(--line)] rounded-[12px] p-5 space-y-5 shadow-xs">
            <div className="flex items-center gap-2 text-sm font-bold text-[var(--ink)]">
              <Palette size={18} className="text-[var(--brand)]" />
              <span>Aparência e Cores</span>
            </div>

            {/* Tema Claro / Escuro */}
            <div>
              <label className="block text-xs font-semibold text-[var(--muted)] mb-2">
                Tema Padrão da Página Pública
              </label>
              <div className="grid grid-cols-2 gap-3">
                <button
                  type="button"
                  onClick={() => setThemeMode("dark")}
                  className={`flex items-center justify-center gap-2 p-3 rounded-[8px] border text-xs font-bold transition cursor-pointer ${
                    themeMode === "dark"
                      ? "border-[var(--brand)] bg-[var(--brand-soft)] text-[var(--brand)] shadow-xs"
                      : "border-[var(--line)] bg-[var(--bg)] text-[var(--muted)] hover:text-[var(--ink)]"
                  }`}
                >
                  <Moon size={16} />
                  <span>Modo Escuro</span>
                </button>

                <button
                  type="button"
                  onClick={() => setThemeMode("light")}
                  className={`flex items-center justify-center gap-2 p-3 rounded-[8px] border text-xs font-bold transition cursor-pointer ${
                    themeMode === "light"
                      ? "border-[var(--brand)] bg-[var(--brand-soft)] text-[var(--brand)] shadow-xs"
                      : "border-[var(--line)] bg-[var(--bg)] text-[var(--muted)] hover:text-[var(--ink)]"
                  }`}
                >
                  <Sun size={16} />
                  <span>Modo Claro</span>
                </button>
              </div>
            </div>

            {/* Cor Principal */}
            <div>
              <div className="flex items-center justify-between mb-2">
                <label className="text-xs font-semibold text-[var(--muted)]">
                  Cor Principal da Marca
                </label>
                <span className="text-[11px] font-mono font-medium text-[var(--muted)]">
                  {primaryColor}
                </span>
              </div>

              {/* Color input & Presets */}
              <div className="space-y-3">
                <div className="flex items-center gap-3">
                  <input
                    type="color"
                    value={primaryColor}
                    onChange={(e) => setPrimaryColor(e.target.value.toUpperCase())}
                    className="w-10 h-10 rounded-[8px] border border-[var(--line)] cursor-pointer bg-transparent p-0.5"
                  />
                  <input
                    type="text"
                    value={primaryColor}
                    maxLength={7}
                    onChange={(e) => setPrimaryColor(e.target.value)}
                    className="w-28 px-3 py-2 text-xs font-mono font-semibold rounded-[8px] border border-[var(--line)] bg-[var(--bg)] text-[var(--ink)] focus:outline-none focus:border-[var(--brand)]"
                  />
                  <div
                    style={{ backgroundColor: primaryColor, color: contrastColor }}
                    className="flex-1 px-3 py-2 rounded-[8px] text-xs font-bold text-center border border-black/10 select-none"
                  >
                    Exemplo de botão
                  </div>
                </div>

                <div className="flex flex-wrap gap-2 pt-1">
                  {PRESET_COLORS.map((preset) => (
                    <button
                      key={preset.hex}
                      type="button"
                      title={preset.name}
                      onClick={() => setPrimaryColor(preset.hex)}
                      className={`w-7 h-7 rounded-full border-2 transition-transform cursor-pointer ${
                        primaryColor.toUpperCase() === preset.hex.toUpperCase()
                          ? "scale-110 border-white ring-2 ring-[var(--brand)]"
                          : "border-transparent hover:scale-105"
                      }`}
                      style={{ backgroundColor: preset.hex }}
                    />
                  ))}
                </div>
              </div>
            </div>
          </div>

          {/* Card 2: Imagens (Logo e Capa) */}
          <div className="bg-[var(--surface)] border border-[var(--line)] rounded-[12px] p-5 space-y-5 shadow-xs">
            <div className="flex items-center gap-2 text-sm font-bold text-[var(--ink)]">
              <Upload size={18} className="text-[var(--brand)]" />
              <span>Imagens da Organização</span>
            </div>

            {/* Logo Upload */}
            <div className="flex items-start justify-between gap-4 pt-1">
              <div>
                <p className="text-xs font-bold text-[var(--ink)]">Logo da Organização</p>
                <p className="text-[11px] text-[var(--muted)] mt-0.5 leading-relaxed">
                  Dimensão recomendada: <strong>512 × 512 px (1:1)</strong>. Preferência por PNG ou WebP com fundo transparente.
                </p>
                <div className="mt-3 flex items-center gap-2">
                  <input
                    ref={logoInputRef}
                    type="file"
                    accept="image/png,image/jpeg,image/webp"
                    className="hidden"
                    onChange={handleLogoUpload}
                  />
                  <button
                    type="button"
                    disabled={uploadingLogo}
                    onClick={() => logoInputRef.current?.click()}
                    className="px-3 py-1.5 rounded-[6px] border border-[var(--line)] bg-[var(--bg)] hover:bg-white text-xs font-semibold text-[var(--ink)] transition cursor-pointer"
                  >
                    {uploadingLogo ? "Enviando..." : "Alterar logo"}
                  </button>
                </div>
              </div>

              <div className="w-16 h-16 rounded-[12px] border-2 border-[var(--line)] bg-[var(--bg)] p-1 flex items-center justify-center overflow-hidden shrink-0 relative">
                {logoPreview ? (
                  <img src={logoPreview} alt="Logo" className="w-full h-full object-contain" />
                ) : (
                  <span className="font-extrabold text-sm text-[var(--brand)]">
                    {org.name.slice(0, 2).toUpperCase()}
                  </span>
                )}
              </div>
            </div>

            <div className="border-t border-[var(--line)] pt-4 flex items-start justify-between gap-4">
              <div>
                <p className="text-xs font-bold text-[var(--ink)]">Banner / Capa</p>
                <p className="text-[11px] text-[var(--muted)] mt-0.5 leading-relaxed">
                  Dimensão recomendada: <strong>1920 × 1080 px (16:9)</strong>. Ao enviar, você ajusta o enquadramento com prévias simultâneas desktop e mobile.
                </p>
                <div className="mt-3 flex items-center gap-2">
                  <input
                    ref={coverInputRef}
                    type="file"
                    accept="image/png,image/jpeg,image/webp"
                    className="hidden"
                    onChange={handleCoverFileSelected}
                  />
                  <button
                    type="button"
                    disabled={uploadingCover}
                    onClick={() => coverInputRef.current?.click()}
                    className="px-3 py-1.5 rounded-[6px] border border-[var(--line)] bg-[var(--bg)] hover:bg-white text-xs font-semibold text-[var(--ink)] transition cursor-pointer"
                  >
                    {uploadingCover ? "Processando..." : "Alterar banner"}
                  </button>
                </div>
              </div>

              <div className="w-24 h-14 rounded-[8px] border border-[var(--line)] bg-[var(--bg)] overflow-hidden shrink-0 relative">
                {coverPreview ? (
                  <img src={coverPreview} alt="Capa" className="w-full h-full object-cover" />
                ) : (
                  <div
                    style={{ backgroundColor: primaryColor }}
                    className="w-full h-full flex items-center justify-center text-[10px] font-bold text-white/70"
                  >
                    Cor
                  </div>
                )}
              </div>
            </div>
          </div>
        </div>

        {/* Live Preview Column (5 cols) */}
        <div className="lg:col-span-5 sticky top-6">
          <div className="border border-[var(--line)] rounded-[14px] overflow-hidden bg-[var(--surface)] shadow-md">
            <div className="px-4 py-3 bg-[var(--bg)] border-b border-[var(--line)] flex items-center justify-between">
              <span className="text-xs font-bold text-[var(--ink)] flex items-center gap-1.5">
                <Sparkles size={14} className="text-[var(--accent)]" />
                Pré-visualização em tempo real
              </span>
              <span className="text-[11px] uppercase tracking-wider font-semibold text-[var(--muted)]">
                {themeMode === "dark" ? "Modo Escuro" : "Modo Claro"}
              </span>
            </div>

            {/* Simulated Public Page Window */}
            <div
              className={`p-4 transition-colors duration-200 select-none ${
                themeMode === "dark" ? "bg-[#0B0D10] text-[#F2F4F7]" : "bg-[#F7F7F5] text-[#14181D]"
              }`}
            >
              {/* Simulated Banner */}
              <div
                style={{
                  backgroundColor: coverPreview ? undefined : primaryColor,
                  backgroundImage: coverPreview
                    ? `url(${coverPreview})`
                    : "repeating-linear-gradient(135deg, transparent 0 16px, rgba(255,255,255,0.08) 16px 18px)",
                  backgroundSize: "cover",
                  backgroundPosition: "center",
                }}
                className="h-24 rounded-[10px] relative overflow-hidden"
              />

              {/* Identity Row */}
              <div className="flex items-end gap-3 -mt-6 px-2 relative">
                <div
                  className={`w-14 h-14 rounded-[12px] p-1 flex items-center justify-center font-bold text-base border-2 shadow-sm overflow-hidden shrink-0 ${
                    themeMode === "dark"
                      ? "bg-[#13171C] border-[#0B0D10] text-white"
                      : "bg-white border-[#F7F7F5] text-[#14181D]"
                  }`}
                >
                  {logoPreview ? (
                    <img src={logoPreview} alt="Logo" className="w-full h-full object-contain" />
                  ) : (
                    <span style={{ color: primaryColor }}>{org.name.slice(0, 2).toUpperCase()}</span>
                  )}
                </div>
                <div className="flex-1 min-w-0 pb-1">
                  <p className="text-sm font-extrabold truncate">{org.name}</p>
                  <p className="text-[10px] opacity-60 truncate">
                    {org.addressText || "Rua Exemplo, 123"}
                  </p>
                </div>
              </div>

              {/* Sample Service Card */}
              <div className="mt-4 space-y-2">
                <p className="text-[11px] font-bold opacity-75">Serviço de exemplo</p>
                <div
                  style={{
                    borderColor: primaryColor,
                    backgroundColor: `color-mix(in srgb, ${primaryColor} 10%, ${
                      themeMode === "dark" ? "#13171C" : "#FFFFFF"
                    })`,
                  }}
                  className="p-3 rounded-[10px] border flex items-center justify-between gap-2 shadow-xs"
                >
                  <div>
                    <p className="text-xs font-bold leading-tight">Corte & Alinhamento</p>
                    <p className="text-[10px] opacity-60 mt-0.5">30 min</p>
                  </div>
                  <span className="text-xs font-extrabold">R$ 50,00</span>
                </div>
              </div>

              {/* Sample Action Button */}
              <div className="mt-4">
                <button
                  type="button"
                  style={{ backgroundColor: primaryColor, color: contrastColor }}
                  className="w-full py-2.5 rounded-[8px] text-xs font-extrabold shadow-sm transition"
                >
                  Confirmar Agendamento
                </button>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Banner Focus Editor Modal */}
      {bannerEditorFile && (
        <BannerFocusEditor
          imageFile={bannerEditorFile}
          isOpen={true}
          onClose={() => setBannerEditorFile(null)}
          onConfirm={handleConfirmCroppedBanner}
        />
      )}
    </div>
  );
}
