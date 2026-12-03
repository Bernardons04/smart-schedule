"use client";

import { useEffect, useState, useMemo } from "react";
import { useParams, useRouter, useSearchParams } from "next/navigation";
import Swal from "sweetalert2";
import {
  Calendar as CalendarIcon,
  Clock,
  MapPin,
  Phone,
  ChevronLeft,
  ChevronRight,
  CheckCircle,
  ExternalLink,
  Sparkles,
  ArrowRight,
} from "lucide-react";
import { createClient } from "@/lib/supabase/client";
import {
  getPublicOrganization,
  getAvailability,
  PublicOrganizationResponse,
  PublicService,
  PublicProfessional,
  AvailableSlotDto,
} from "@/lib/api/public";
import { createBooking, BookingResponse } from "@/lib/api/bookings";
import { isApiError } from "@/lib/api/errors";
import { getCurrentUser } from "@/lib/api/professionals";
import { formatTimeSaoPaulo, formatDateSaoPaulo } from "@/lib/date";
import { getContrastTextColor } from "@/lib/colorUtils";

interface StoredBookingState {
  slug: string;
  serviceId: string;
  professionalId: string;
  date: string;
  startTime: string;
  timestamp: number;
}

const WEEKDAYS = ["dom", "seg", "ter", "qua", "qui", "sex", "sáb"];

export default function PublicBookingPage() {
  const params = useParams();
  const searchParams = useSearchParams();
  const router = useRouter();
  const slug = params.slug as string;

  const [org, setOrg] = useState<PublicOrganizationResponse | null>(null);
  const [loadingOrg, setLoadingOrg] = useState(true);
  const [errorOrg, setErrorOrg] = useState<string | null>(null);

  // Selection state
  const [selectedService, setSelectedService] = useState<PublicService | null>(null);
  const [selectedProfessional, setSelectedProfessional] = useState<PublicProfessional | null>(null);
  const [selectedDate, setSelectedDate] = useState<string>("");
  const [dateOffset, setDateOffset] = useState<number>(0); // pagination offset in days from today
  const [slots, setSlots] = useState<AvailableSlotDto[]>([]);
  const [loadingSlots, setLoadingSlots] = useState(false);
  const [selectedSlot, setSelectedSlot] = useState<AvailableSlotDto | null>(null);

  // Auth & Phone state
  const [userToken, setUserToken] = useState<string | null>(null);
  const [userEmail, setUserEmail] = useState<string | null>(null);
  const [userName, setUserName] = useState<string | null>(null);
  const [existingPhone, setExistingPhone] = useState<string | null>(null);
  const [phoneInput, setPhoneInput] = useState<string>("");
  const [phoneError, setPhoneError] = useState<string | null>(null);

  const [submitting, setSubmitting] = useState(false);
  const [bookingSuccess, setBookingSuccess] = useState<BookingResponse | null>(null);

  // Formatting helpers
  function formatMoney(cents: number) {
    return new Intl.NumberFormat("pt-BR", {
      style: "currency",
      currency: "BRL",
    }).format(cents / 100);
  }

  // Generate 7 days for the carousel starting at today + dateOffset
  const visibleDays = useMemo(() => {
    const list: { dateStr: string; dayNum: number; weekday: string; monthName: string; isPast: boolean }[] = [];
    const today = new Date();
    today.setHours(0, 0, 0, 0);

    for (let i = 0; i < 7; i++) {
      const d = new Date(today);
      d.setDate(today.getDate() + dateOffset + i);
      const year = d.getFullYear();
      const month = String(d.getMonth() + 1).padStart(2, "0");
      const day = String(d.getDate()).padStart(2, "0");
      const dateStr = `${year}-${month}-${day}`;
      const weekday = WEEKDAYS[d.getDay()];
      const monthName = d.toLocaleDateString("pt-BR", { month: "long" });
      const isPast = d < today;

      list.push({ dateStr, dayNum: d.getDate(), weekday, monthName, isPast });
    }
    return list;
  }, [dateOffset]);

  // Load public organization info
  useEffect(() => {
    async function loadOrg() {
      try {
        setLoadingOrg(true);
        const data = await getPublicOrganization(slug);
        setOrg(data);
      } catch (err: any) {
        setErrorOrg(err.message || "Organização não encontrada");
      } finally {
        setLoadingOrg(false);
      }
    }
    if (slug) {
      loadOrg();
    }
  }, [slug]);

  // Check auth session and profile
  useEffect(() => {
    async function checkAuth() {
      const supabase = createClient();
      const {
        data: { session },
      } = await supabase.auth.getSession();

      if (session?.access_token) {
        setUserToken(session.access_token);
        setUserEmail(session.user.email || null);
        try {
          const profile = await getCurrentUser(session.access_token);
          setUserName(profile.name || null);
          if (profile.phone) {
            setExistingPhone(profile.phone);
            setPhoneInput(profile.phone);
          }
        } catch {
          // ignore profile fetch error
        }
      }
    }
    checkAuth();
  }, []);

  // Handle restoring saved state after OAuth resume
  useEffect(() => {
    if (!org) return;

    const isResume = searchParams.get("resume") === "true";
    if (isResume) {
      const storageKey = `smartschedule_pending_${slug}`;
      const savedRaw = sessionStorage.getItem(storageKey);
      if (savedRaw) {
        try {
          const saved: StoredBookingState = JSON.parse(savedRaw);
          const isExpired = Date.now() - saved.timestamp > 30 * 60 * 1000; // 30 min TTL
          if (!isExpired && saved.slug === slug) {
            const foundService = org.services.find((s) => s.id === saved.serviceId);
            const foundProf = org.professionals.find((p) => p.id === saved.professionalId);

            if (foundService && foundProf) {
              setSelectedService(foundService);
              setSelectedProfessional(foundProf);
              setSelectedDate(saved.date);

              // Position carousel offset so saved date is visible
              const today = new Date();
              today.setHours(0, 0, 0, 0);
              const target = new Date(saved.date + "T00:00:00");
              const diffDays = Math.floor((target.getTime() - today.getTime()) / (1000 * 60 * 60 * 24));
              if (diffDays >= 0) {
                setDateOffset(diffDays);
              }

              // Reload slots for that date
              getAvailability(org.id, foundProf.id, foundService.id, saved.date)
                .then((res) => {
                  setSlots(res.slots || []);
                  const matchedSlot = res.slots.find(
                    (s) => s.startTime === saved.startTime && s.available !== false
                  );
                  if (matchedSlot) {
                    setSelectedSlot(matchedSlot);
                  } else {
                    Swal.fire({
                      icon: "info",
                      title: "Horário Indisponível",
                      text: "O horário que você havia selecionado foi preenchido ou expirou. Por favor, escolha um novo horário disponível.",
                      background: org.themeMode === "light" ? "#fff" : "#13171C",
                      color: org.themeMode === "light" ? "#14181D" : "#F2F4F7",
                      confirmButtonColor: org.primaryColor || "#0F5257",
                    });
                  }
                })
                .catch(() => {});
            }
          }
        } catch {
          // invalid storage, clear
        } finally {
          sessionStorage.removeItem(storageKey);
        }
      }
    }
  }, [org, searchParams, slug]);

  // Load availability when service, professional, and date are chosen
  useEffect(() => {
    async function fetchSlots() {
      if (!org || !selectedService || !selectedProfessional || !selectedDate) {
        setSlots([]);
        setSelectedSlot(null);
        return;
      }

      setLoadingSlots(true);
      try {
        const res = await getAvailability(
          org.id,
          selectedProfessional.id,
          selectedService.id,
          selectedDate
        );
        setSlots(res.slots || []);
        // If current slot is no longer in slots, clear it
        if (selectedSlot && !res.slots.some((s) => s.startTime === selectedSlot.startTime && s.available !== false)) {
          setSelectedSlot(null);
        }
      } catch (err: any) {
        setSlots([]);
        Swal.fire({
          icon: "error",
          title: "Erro",
          text: err.message || "Erro ao consultar horários disponíveis.",
          background: org.themeMode === "light" ? "#fff" : "#13171C",
          color: org.themeMode === "light" ? "#14181D" : "#F2F4F7",
          confirmButtonColor: org.primaryColor || "#0F5257",
        });
      } finally {
        setLoadingSlots(false);
      }
    }

    fetchSlots();
  }, [org, selectedService, selectedProfessional, selectedDate]);

  // Format phone mask (99) 99999-9999
  function handlePhoneChange(value: string) {
    const raw = value.replace(/\D/g, "");
    let formatted = raw;
    if (raw.length <= 11) {
      if (raw.length > 2) formatted = `(${raw.slice(0, 2)}) ${raw.slice(2)}`;
      if (raw.length > 7) formatted = `(${raw.slice(0, 2)}) ${raw.slice(2, 7)}-${raw.slice(7, 11)}`;
    }
    setPhoneInput(formatted);
    setPhoneError(null);
  }

  // Convert Brazilian phone or international to E.164
  function parseToE164(input: string): string | null {
    const digits = input.replace(/\D/g, "");
    if (digits.length === 10 || digits.length === 11) {
      return `+55${digits}`;
    }
    if (input.startsWith("+") && digits.length >= 10 && digits.length <= 15) {
      return `+${digits}`;
    }
    return null;
  }

  // Initiate OAuth with Google saving state to sessionStorage
  async function handleLoginToBook() {
    if (!selectedService || !selectedProfessional || !selectedDate || !selectedSlot) {
      return;
    }

    const storageKey = `smartschedule_pending_${slug}`;
    const state: StoredBookingState = {
      slug,
      serviceId: selectedService.id,
      professionalId: selectedProfessional.id,
      date: selectedDate,
      startTime: selectedSlot.startTime,
      timestamp: Date.now(),
    };
    sessionStorage.setItem(storageKey, JSON.stringify(state));

    const origin = window.location.origin;
    const nextPath = encodeURIComponent(`/schedule/${slug}?resume=true`);

    const supabase = createClient();
    await supabase.auth.signInWithOAuth({
      provider: "google",
      options: {
        redirectTo: `${origin}/auth/callback?next=${nextPath}`,
      },
    });
  }

  // Handle final booking submission
  async function handleConfirmBooking() {
    if (!org || !selectedService || !selectedProfessional || !selectedSlot) return;

    if (!userToken) {
      handleLoginToBook();
      return;
    }

    // Phone validation if user has no existing phone
    let phoneToSend: string | undefined = undefined;
    if (!existingPhone) {
      const e164 = parseToE164(phoneInput);
      if (!e164) {
        setPhoneError("Por favor, informe um telefone válido com DDD (ex: (11) 99999-9999).");
        return;
      }
      phoneToSend = e164;
    }

    try {
      setSubmitting(true);
      const res = await createBooking(userToken, org.id, {
        professionalId: selectedProfessional.id,
        serviceId: selectedService.id,
        startTime: selectedSlot.startTime,
        customerPhone: phoneToSend,
      });

      setBookingSuccess(res);
      Swal.fire({
        icon: "success",
        title: "Agendamento Confirmado!",
        text: `Seu agendamento foi realizado com sucesso.`,
        background: org.themeMode === "light" ? "#fff" : "#13171C",
        color: org.themeMode === "light" ? "#14181D" : "#F2F4F7",
        confirmButtonColor: "#10b981",
      });
    } catch (err: unknown) {
      if (isApiError(err) && err.status === 409) {
        Swal.fire({
          icon: "warning",
          title: "Horário Ocupado",
          text: err.detail || err.title || "Este horário acabou de ser reservado por outro cliente. Por favor, escolha outro horário disponível.",
          background: org.themeMode === "light" ? "#fff" : "#13171C",
          color: org.themeMode === "light" ? "#14181D" : "#F2F4F7",
          confirmButtonColor: org.primaryColor || "#0F5257",
        });
        if (selectedDate) {
          getAvailability(org.id, selectedProfessional.id, selectedService.id, selectedDate)
            .then((r) => setSlots(r.slots || []))
            .catch(() => {});
        }
        setSelectedSlot(null);
      } else if (isApiError(err) && err.status === 422) {
        Swal.fire({
          icon: "error",
          title: "Não foi possível agendar",
          text: err.detail || err.title || "O horário solicitado não atende às regras de agendamento (horário no passado ou fora do expediente).",
          background: org.themeMode === "light" ? "#fff" : "#13171C",
          color: org.themeMode === "light" ? "#14181D" : "#F2F4F7",
          confirmButtonColor: "#ef4444",
        });
      } else {
        const errorMsg = isApiError(err) ? (err.detail || err.title || err.message) : (err instanceof Error ? err.message : "Não foi possível confirmar o agendamento.");
        Swal.fire({
          icon: "error",
          title: "Erro no Agendamento",
          text: errorMsg,
          background: org.themeMode === "light" ? "#fff" : "#13171C",
          color: org.themeMode === "light" ? "#14181D" : "#F2F4F7",
          confirmButtonColor: "#ef4444",
        });
      }
    } finally {
      setSubmitting(false);
    }
  }

  // Filter professionals that offer selected service
  const availableProfessionals = useMemo(() => {
    if (!org || !selectedService) return [];
    return org.professionals.filter((p) => p.serviceIds.includes(selectedService.id));
  }, [org, selectedService]);

  const availableSlotsOnly = useMemo(() => {
    return slots.filter((s) => s.available !== false);
  }, [slots]);

  // Group slots into Morning (< 12:00), Afternoon (12:00 - 18:00), Evening (>= 18:00)
  const groupedSlots = useMemo(() => {
    const morning: AvailableSlotDto[] = [];
    const afternoon: AvailableSlotDto[] = [];
    const evening: AvailableSlotDto[] = [];

    availableSlotsOnly.forEach((s) => {
      const timeStr = formatTimeSaoPaulo(s.startTime); // "HH:mm"
      const hour = parseInt(timeStr.split(":")[0], 10);
      if (hour < 12) {
        morning.push(s);
      } else if (hour < 18) {
        afternoon.push(s);
      } else {
        evening.push(s);
      }
    });

    return [
      { name: "Manhã", slots: morning },
      { name: "Tarde", slots: afternoon },
      { name: "Noite", slots: evening },
    ].filter((g) => g.slots.length > 0);
  }, [availableSlotsOnly]);

  if (loadingOrg) {
    return (
      <div className="min-h-screen bg-[#0B0D10] text-zinc-400 flex items-center justify-center text-sm font-medium">
        Carregando informações do estabelecimento...
      </div>
    );
  }

  if (errorOrg || !org) {
    return (
      <div className="min-h-screen bg-[#0B0D10] flex flex-col items-center justify-center p-4">
        <h1 className="text-2xl font-extrabold text-white mb-2">Estabelecimento não encontrado</h1>
        <p className="text-zinc-400 mb-6 text-sm">{errorOrg || "A página solicitada não existe."}</p>
        <button
          onClick={() => router.push("/")}
          className="px-5 py-2.5 bg-zinc-800 hover:bg-zinc-700 text-white font-semibold rounded-lg text-sm transition"
        >
          Voltar ao Início
        </button>
      </div>
    );
  }

  const brandColor = org.primaryColor || "#0F5257";
  const onBrandColor = getContrastTextColor(brandColor);
  const isDark = org.themeMode !== "light";

  return (
    <div
      data-theme={isDark ? "dark" : "light"}
      style={
        {
          "--brand": brandColor,
          "--on-brand": onBrandColor,
          "--bg": isDark ? "#0B0D10" : "#F7F7F5",
          "--surface": isDark ? "#13171C" : "#FFFFFF",
          "--ink": isDark ? "#F2F4F7" : "#14181D",
          "--muted": isDark ? "#98A2B3" : "#5F6B76",
          "--line": isDark ? "#242B33" : "#E3E5E8",
        } as React.CSSProperties
      }
      className="bg-[var(--bg)] text-[var(--ink)] flex flex-col pb-28 md:pb-16 font-sans transition-colors duration-150"
    >
      {/* 1. Header Banner / Cover */}
      <div
        role="img"
        aria-label="Capa da organização"
        style={{
          backgroundColor: org.coverUrl ? undefined : brandColor,
          backgroundImage: org.coverUrl
            ? `url(${org.coverUrl})`
            : "repeating-linear-gradient(135deg, transparent 0 22px, rgba(255,255,255,0.08) 22px 24px)",
          backgroundSize: "cover",
          backgroundPosition: "center",
        }}
        className="h-48 sm:h-64 w-full relative overflow-hidden"
      />

      {/* Organization Info Bar */}
      <header className="max-w-5xl mx-auto w-full px-5">
        <div className="flex flex-col sm:flex-row items-start sm:items-end justify-between gap-4 relative">
          {/* Logo + Titles */}
          <div className="flex flex-col sm:flex-row items-start sm:items-start gap-4">
            <div
              className="-mt-10 sm:-mt-12 w-20 h-20 sm:w-36 sm:h-36 rounded-[18px] bg-[var(--surface)] border-4 border-[var(--bg)] shadow-md flex items-center justify-center font-extrabold text-2xl shrink-0 overflow-hidden relative z-10"
              style={{ color: brandColor }}
            >
              {org.logoUrl ? (
                <img src={org.logoUrl} alt={org.name} className="w-full h-full object-contain rounded-[12px]" />
              ) : (
                <span>{org.name.slice(0, 2).toUpperCase()}</span>
              )}
            </div>

            <div className="pt-1.5 sm:pt-3">
              <h1 className="text-xl sm:text-2xl font-extrabold tracking-tight leading-tight">
                {org.name}
              </h1>
              {org.addressText && (
                <p className="text-xs sm:text-sm text-[var(--muted)] flex items-center gap-1.5 mt-0.5">
                  <MapPin size={13} className="shrink-0" />
                  <span>{org.addressText}</span>
                </p>
              )}
              {org.contactPhone && (
                <p className="text-xs text-[var(--muted)] flex items-center gap-1.5 mt-0.5">
                  <Phone size={13} className="shrink-0" />
                  <a
                    href={`https://wa.me/${org.contactPhone.replace(/\D/g, "")}`}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="hover:underline"
                  >
                    {org.contactPhone}
                  </a>
                </p>
              )}
            </div>
          </div>

          {/* Top Right Action: Meus Agendamentos */}
          <div className="self-end sm:self-auto sm:pb-1">
            <button
              onClick={() => router.push("/meus-agendamentos")}
              className="px-3.5 py-2 rounded-[8px] border border-[var(--line)] bg-[var(--surface)] hover:opacity-90 text-xs font-semibold text-[var(--ink)] shadow-xs transition cursor-pointer"
            >
              Meus agendamentos
            </button>
          </div>
        </div>
      </header>

      {/* Main Grid: Steps + Sticky Summary */}
      <main className="max-w-5xl mx-auto w-full px-5 mt-9 flex-1">
        {bookingSuccess ? (
          <div className="p-8 sm:p-12 rounded-[16px] border border-emerald-500/30 bg-emerald-950/15 text-center space-y-5 max-w-2xl mx-auto shadow-md">
            <div className="w-14 h-14 bg-emerald-500/20 text-emerald-400 rounded-full flex items-center justify-center mx-auto text-3xl">
              ✓
            </div>
            <h2 className="text-2xl font-extrabold tracking-tight">Agendamento Confirmado!</h2>
            <p className="text-sm text-[var(--muted)] max-w-md mx-auto">
              Seu horário para <strong className="text-[var(--ink)]">{bookingSuccess.serviceNameSnapshot}</strong> com{" "}
              <strong className="text-[var(--ink)]">{selectedProfessional?.name}</strong> foi reservado com sucesso.
            </p>

            <div className="bg-[var(--surface)] p-5 rounded-[12px] border border-[var(--line)] text-sm space-y-3 text-left max-w-sm mx-auto shadow-xs">
              <div>
                <span className="text-[11px] font-bold text-[var(--muted)] uppercase tracking-wider block">
                  Data e Horário
                </span>
                <span className="font-semibold text-[var(--ink)]">
                  {formatDateSaoPaulo(bookingSuccess.startTime)} às {formatTimeSaoPaulo(bookingSuccess.startTime)}
                </span>
              </div>
              <div>
                <span className="text-[11px] font-bold text-[var(--muted)] uppercase tracking-wider block">
                  Duração
                </span>
                <span className="font-semibold text-[var(--ink)]">
                  {bookingSuccess.durationMinutesSnapshot} minutos
                </span>
              </div>
              <div>
                <span className="text-[11px] font-bold text-[var(--muted)] uppercase tracking-wider block">
                  Total
                </span>
                <span className="font-extrabold text-base text-[var(--ink)]">
                  {formatMoney(bookingSuccess.priceCentsSnapshot)}
                </span>
              </div>
            </div>

            <div className="pt-2 flex flex-col sm:flex-row gap-3 justify-center">
              <button
                onClick={() => router.push("/meus-agendamentos")}
                style={{ backgroundColor: brandColor, color: onBrandColor }}
                className="px-6 py-2.5 rounded-[10px] font-bold text-xs shadow-xs transition hover:opacity-95 cursor-pointer"
              >
                Ver meus agendamentos
              </button>
              <button
                onClick={() => {
                  setBookingSuccess(null);
                  setSelectedSlot(null);
                }}
                className="px-6 py-2.5 rounded-[10px] border border-[var(--line)] bg-[var(--surface)] hover:opacity-90 font-semibold text-xs text-[var(--ink)] transition cursor-pointer"
              >
                Fazer outro agendamento
              </button>
            </div>
          </div>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-12 gap-10 items-start">
            {/* Left Steps Column (7 cols on desktop) */}
            <div className="md:col-span-7 lg:col-span-8 space-y-8">
              {/* Step 1: Escolha um serviço */}
              <section id="step-services" className="space-y-4">
                <div className="flex items-center gap-3">
                  <span
                    style={{ backgroundColor: brandColor, color: onBrandColor }}
                    className="w-6 h-6 rounded-full text-xs font-extrabold flex items-center justify-center shrink-0"
                  >
                    1
                  </span>
                  <h2 className="text-base sm:text-lg font-bold tracking-tight">Escolha um serviço</h2>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  {org.services.map((service) => {
                    const isSelected = selectedService?.id === service.id;
                    return (
                      <button
                        key={service.id}
                        type="button"
                        onClick={() => {
                          setSelectedService(service);
                          // Auto select professional if only 1 available
                          const matching = org.professionals.filter((p) => p.serviceIds.includes(service.id));
                          if (matching.length === 1) {
                            setSelectedProfessional(matching[0]);
                          } else if (selectedProfessional && !matching.some((p) => p.id === selectedProfessional.id)) {
                            setSelectedProfessional(null);
                          }
                          setSelectedSlot(null);
                        }}
                        style={
                          isSelected
                            ? {
                                borderColor: brandColor,
                                backgroundColor: `color-mix(in srgb, ${brandColor} 10%, var(--surface))`,
                              }
                            : undefined
                        }
                        className={`text-left p-4 rounded-[12px] border transition flex flex-col justify-between gap-3 shadow-xs cursor-pointer ${
                          isSelected
                            ? ""
                            : "border-[var(--line)] bg-[var(--surface)] hover:border-[var(--muted)]"
                        }`}
                      >
                        <div className="space-y-1.5">
                          {service.imageUrl && (
                            <div className="w-full aspect-[4/3] rounded-[8px] overflow-hidden mb-2 relative bg-black/10">
                              <img src={service.imageUrl} alt={service.name} className="w-full h-full object-cover" />
                            </div>
                          )}
                          <div className="flex items-start justify-between gap-2">
                            <h3 className="font-bold text-sm leading-snug">{service.name}</h3>
                            <span className="font-extrabold text-sm whitespace-nowrap">
                              {formatMoney(service.priceCents)}
                            </span>
                          </div>
                          {service.description && (
                            <p className="text-xs text-[var(--muted)] line-clamp-2 leading-relaxed">
                              {service.description}
                            </p>
                          )}
                        </div>

                        <div className="text-[11px] font-semibold text-[var(--muted)] flex items-center gap-1.5 mt-auto pt-1">
                          <Clock size={12} />
                          <span>{service.durationMinutes} min</span>
                        </div>
                      </button>
                    );
                  })}
                </div>
              </section>

              {/* Step 2: Escolha o profissional */}
              <section id="step-professionals" className="space-y-4 pt-6 border-t border-[var(--line)]">
                <div className="flex items-center gap-3">
                  <span
                    style={{ backgroundColor: brandColor, color: onBrandColor }}
                    className="w-6 h-6 rounded-full text-xs font-extrabold flex items-center justify-center shrink-0"
                  >
                    2
                  </span>
                  <h2 className="text-base sm:text-lg font-bold tracking-tight">Escolha o profissional</h2>
                </div>

                {!selectedService ? (
                  <p className="text-xs text-[var(--muted)] italic">
                    Selecione um serviço acima para ver os profissionais disponíveis.
                  </p>
                ) : availableProfessionals.length === 0 ? (
                  <div className="p-4 rounded-[10px] bg-[var(--surface)] border border-[var(--line)] text-xs text-[var(--muted)]">
                    Nenhum profissional habilitado para este serviço no momento.
                  </div>
                ) : (
                  <div>
                    <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
                      {availableProfessionals.map((prof) => {
                        const isSelected = selectedProfessional?.id === prof.id;
                        return (
                          <button
                            key={prof.id}
                            type="button"
                            onClick={() => {
                              setSelectedProfessional(prof);
                              setSelectedSlot(null);
                            }}
                            style={
                              isSelected
                                ? {
                                    borderColor: brandColor,
                                    backgroundColor: `color-mix(in srgb, ${brandColor} 10%, var(--surface))`,
                                  }
                                : undefined
                            }
                            className={`p-3 rounded-[12px] border transition flex items-center gap-3 text-left shadow-xs cursor-pointer ${
                              isSelected
                                ? ""
                                : "border-[var(--line)] bg-[var(--surface)] hover:border-[var(--muted)]"
                            }`}
                          >
                            <div
                              style={{
                                backgroundColor: `color-mix(in srgb, ${brandColor} 18%, var(--surface))`,
                                color: brandColor,
                              }}
                              className="w-10 h-10 rounded-full flex items-center justify-center font-extrabold text-sm shrink-0 overflow-hidden"
                            >
                              {prof.avatarUrl ? (
                                <img src={prof.avatarUrl} alt={prof.name} className="w-full h-full object-cover" />
                              ) : (
                                <span>{prof.name.slice(0, 1).toUpperCase()}</span>
                              )}
                            </div>

                            <div className="min-w-0">
                              <h3 className="text-xs font-bold truncate leading-tight">{prof.name}</h3>
                              {prof.bio && (
                                <p className="text-[11px] text-[var(--muted)] truncate mt-0.5">{prof.bio}</p>
                              )}
                            </div>
                          </button>
                        );
                      })}
                    </div>

                    {/* <p className="text-[11px] text-[var(--muted)] mt-2.5">
                      {availableProfessionals.length === 1
                        ? "Este é o único profissional que realiza este serviço."
                        : "Mostramos apenas os profissionais que realizam o serviço escolhido."}
                    </p> */}
                  </div>
                )}
              </section>

              {/* Step 3: Data e Horário com Carrossel e Setas */}
              <section id="step-when" className="space-y-4 pt-6 border-t border-[var(--line)]">
                <div className="flex items-center gap-3">
                  <span
                    style={{ backgroundColor: brandColor, color: onBrandColor }}
                    className="w-6 h-6 rounded-full text-xs font-extrabold flex items-center justify-center shrink-0"
                  >
                    3
                  </span>
                  <h2 className="text-base sm:text-lg font-bold tracking-tight">Data e horário</h2>
                </div>

                {!selectedProfessional ? (
                  <p className="text-xs text-[var(--muted)] italic">
                    Escolha o profissional para consultar os dias e horários livres.
                  </p>
                ) : (
                  <div className="space-y-5">
                    {/* Carousel Header with Navigation Arrows */}
                    <div className="flex items-center justify-between">
                      <span className="text-xs font-bold text-[var(--muted)] capitalize">
                        {visibleDays[0]?.monthName || ""}
                      </span>

                      <div className="flex items-center gap-1.5">
                        <button
                          type="button"
                          disabled={dateOffset <= 0}
                          onClick={() => setDateOffset((prev) => Math.max(0, prev - 7))}
                          title="Dias anteriores"
                          className="p-1.5 rounded-[6px] border border-[var(--line)] bg-[var(--surface)] hover:opacity-90 disabled:opacity-30 disabled:cursor-not-allowed text-[var(--ink)] cursor-pointer transition"
                        >
                          <ChevronLeft size={16} />
                        </button>
                        <button
                          type="button"
                          onClick={() => setDateOffset((prev) => prev + 7)}
                          title="Próximos dias"
                          className="p-1.5 rounded-[6px] border border-[var(--line)] bg-[var(--surface)] hover:opacity-90 text-[var(--ink)] cursor-pointer transition"
                        >
                          <ChevronRight size={16} />
                        </button>
                      </div>
                    </div>

                    {/* Carousel Days Strip */}
                    <div className="grid grid-cols-7 gap-2">
                      {visibleDays.map((d) => {
                        const isSelected = selectedDate === d.dateStr;
                        return (
                          <button
                            key={d.dateStr}
                            type="button"
                            disabled={d.isPast}
                            onClick={() => {
                              setSelectedDate(d.dateStr);
                              setSelectedSlot(null);
                            }}
                            style={
                              isSelected
                                ? { backgroundColor: brandColor, color: onBrandColor, borderColor: brandColor }
                                : undefined
                            }
                            className={`py-2.5 rounded-[10px] border text-center transition cursor-pointer select-none ${
                              isSelected
                                ? "shadow-sm font-bold"
                                : d.isPast
                                ? "opacity-30 border-[var(--line)] cursor-not-allowed"
                                : "border-[var(--line)] bg-[var(--surface)] hover:border-[var(--muted)]"
                            }`}
                          >
                            <span className="block text-[11px] capitalize opacity-75">{d.weekday}</span>
                            <b className="text-base sm:text-lg font-extrabold leading-tight">{d.dayNum}</b>
                          </button>
                        );
                      })}
                    </div>

                    {/* Slots Area */}
                    {!selectedDate ? (
                      <p className="text-xs text-[var(--muted)] italic pt-2">
                        Selecione um dia acima para visualizar os horários.
                      </p>
                    ) : loadingSlots ? (
                      <div className="p-6 rounded-[10px] border border-dashed border-[var(--line)] bg-[var(--surface)] text-center text-xs text-[var(--muted)]">
                        Consultando horários disponíveis em tempo real...
                      </div>
                    ) : availableSlotsOnly.length === 0 ? (
                      <div className="p-5 rounded-[12px] border border-dashed border-[var(--line)] bg-[var(--surface)] space-y-1.5">
                        <b className="text-xs font-bold block text-[var(--ink)]">
                          Sem horários disponíveis neste dia.
                        </b>
                        <p className="text-[11px] text-[var(--muted)]">
                          O profissional pode estar de folga ou todos os horários já foram preenchidos.
                          Tente avançar para outro dia na barra acima.
                        </p>
                      </div>
                    ) : (
                      <div className="space-y-4 pt-1">
                        {groupedSlots.map((grp) => (
                          <div key={grp.name} className="space-y-2">
                            <h3 className="text-[11px] font-bold text-[var(--muted)] uppercase tracking-wider">
                              {grp.name}
                            </h3>
                            <div className="grid grid-cols-4 sm:grid-cols-6 gap-2">
                              {grp.slots.map((slot) => {
                                const isSelected = selectedSlot?.startTime === slot.startTime;
                                return (
                                  <button
                                    key={slot.startTime}
                                    type="button"
                                    onClick={() => setSelectedSlot(slot)}
                                    style={
                                      isSelected
                                        ? { backgroundColor: brandColor, color: onBrandColor, borderColor: brandColor }
                                        : undefined
                                    }
                                    className={`py-2 rounded-[8px] border text-center font-bold text-xs font-mono transition cursor-pointer ${
                                      isSelected
                                        ? "shadow-sm"
                                        : "border-[var(--line)] bg-[var(--surface)] hover:border-[var(--muted)] text-[var(--ink)]"
                                    }`}
                                  >
                                    {formatTimeSaoPaulo(slot.startTime)}
                                  </button>
                                );
                              })}
                            </div>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                )}
              </section>
            </div>

            {/* Right Sticky Summary (5 cols on desktop) */}
            <aside className="hidden md:block md:col-span-5 lg:col-span-4 sticky top-6">
              <div className="bg-[var(--surface)] border border-[var(--line)] rounded-[14px] p-5 shadow-sm space-y-5">
                <h2 className="text-sm font-extrabold tracking-tight">Seu agendamento</h2>

                <dl className="space-y-3.5 text-xs">
                  <div>
                    <dt className="text-[11px] text-[var(--muted)] font-medium">Serviço</dt>
                    <dd className="font-bold text-[var(--ink)] mt-0.5">
                      {selectedService ? `${selectedService.name} · ${selectedService.durationMinutes} min` : "—"}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-[11px] text-[var(--muted)] font-medium">Profissional</dt>
                    <dd className="font-bold text-[var(--ink)] mt-0.5">
                      {selectedProfessional ? selectedProfessional.name : "—"}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-[11px] text-[var(--muted)] font-medium">Data e horário</dt>
                    <dd className="font-bold text-[var(--ink)] mt-0.5">
                      {selectedSlot && selectedDate
                        ? `${formatDateSaoPaulo(selectedSlot.startTime)}, às ${formatTimeSaoPaulo(
                            selectedSlot.startTime
                          )}`
                        : "—"}
                    </dd>
                  </div>
                </dl>

                {/* Customer info & Phone if needed */}
                {userToken ? (
                  <div className="pt-3 border-t border-[var(--line)] space-y-2.5 text-xs">
                    <p className="text-[11px] text-[var(--muted)]">
                      Conectado como: <strong className="text-[var(--ink)]">{userName || userEmail}</strong>
                    </p>

                    {existingPhone ? (
                      <p className="text-[11px] text-[var(--muted)]">
                        WhatsApp: <strong className="text-[var(--ink)]">{existingPhone}</strong>
                      </p>
                    ) : (
                      <div className="space-y-1">
                        <label className="block text-[11px] font-bold text-[var(--ink)]">
                          Telefone (WhatsApp) <span className="text-rose-500">*</span>
                        </label>
                        <input
                          type="tel"
                          placeholder="(11) 99999-9999"
                          value={phoneInput}
                          onChange={(e) => handlePhoneChange(e.target.value)}
                          className="w-full bg-[var(--bg)] border border-[var(--line)] rounded-[8px] px-3 py-1.5 text-xs text-[var(--ink)] focus:outline-none focus:border-[var(--brand)]"
                        />
                        {phoneError && <p className="text-[10px] text-rose-500">{phoneError}</p>}
                      </div>
                    )}
                  </div>
                ) : (
                  <div className="pt-2 border-t border-[var(--line)] text-[11px] text-[var(--muted)]">
                    Você entrará com sua conta Google na confirmação.
                  </div>
                )}

                {/* Total */}
                <div className="pt-3 border-t border-[var(--line)] flex items-baseline justify-between">
                  <span className="text-xs text-[var(--muted)] font-medium">Total no local</span>
                  <b className="text-xl font-extrabold tracking-tight">
                    {selectedService ? formatMoney(selectedService.priceCents) : "R$ 0,00"}
                  </b>
                </div>

                {/* Action button */}
                <button
                  type="button"
                  disabled={!selectedService || !selectedProfessional || !selectedSlot || submitting}
                  onClick={handleConfirmBooking}
                  style={
                    selectedService && selectedProfessional && selectedSlot
                      ? { backgroundColor: brandColor, color: onBrandColor }
                      : undefined
                  }
                  className="w-full py-3 rounded-[10px] font-bold text-xs transition disabled:opacity-40 disabled:cursor-not-allowed shadow-xs cursor-pointer flex items-center justify-center gap-2"
                >
                  <span>
                    {submitting
                      ? "Confirmando..."
                      : userToken
                      ? "Confirmar agendamento"
                      : "Entrar com Google e Agendar"}
                  </span>
                </button>
              </div>
            </aside>
          </div>
        )}

        <footer className="mt-16 pt-6 border-t border-[var(--line)] text-center text-xs text-[var(--muted)]">
          Agendamento inteligente por <strong className="text-[var(--ink)]">SmartSchedule</strong>
        </footer>
      </main>

      {/* Mobile Fixed Bottom Summary Bar */}
      {!bookingSuccess && (
        <div className="md:hidden fixed left-0 right-0 bottom-0 bg-[var(--surface)] border-t border-[var(--line)] p-3 px-4 z-40 flex items-center justify-between gap-4 shadow-lg">
          <div className="min-w-0">
            <span className="text-[11px] text-[var(--muted)] block truncate">
              {selectedService
                ? `${selectedService.name} ${
                    selectedSlot ? `· ${formatTimeSaoPaulo(selectedSlot.startTime)}` : ""
                  }`
                : "Selecione um serviço"}
            </span>
            <b className="text-base font-extrabold leading-tight">
              {selectedService ? formatMoney(selectedService.priceCents) : "R$ 0,00"}
            </b>
          </div>

          <button
            type="button"
            disabled={!selectedService || !selectedProfessional || !selectedSlot || submitting}
            onClick={handleConfirmBooking}
            style={
              selectedService && selectedProfessional && selectedSlot
                ? { backgroundColor: brandColor, color: onBrandColor }
                : undefined
            }
            className="px-5 py-2.5 rounded-[8px] font-bold text-xs disabled:opacity-40 disabled:cursor-not-allowed shrink-0 transition shadow-xs cursor-pointer"
          >
            {submitting ? "..." : userToken ? "Confirmar" : "Agendar"}
          </button>
        </div>
      )}
    </div>
  );
}
