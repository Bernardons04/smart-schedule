"use client";

import { useEffect, useState } from "react";
import { useParams, useRouter, useSearchParams } from "next/navigation";
import Swal from "sweetalert2";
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

interface StoredBookingState {
  slug: string;
  serviceId: string;
  professionalId: string;
  date: string;
  startTime: string;
  timestamp: number;
}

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

  // Format currency helper
  function formatMoney(cents: number) {
    return new Intl.NumberFormat("pt-BR", {
      style: "currency",
      currency: "BRL",
    }).format(cents / 100);
  }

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

              // Reload slots for that date
              getAvailability(org.id, foundProf.id, foundService.id, saved.date)
                .then((res) => {
                  setSlots(res.slots || []);
                  const matchedSlot = res.slots.find(
                    (s) => s.startTime === saved.startTime && s.available
                  );
                  if (matchedSlot) {
                    setSelectedSlot(matchedSlot);
                  } else {
                    Swal.fire({
                      icon: "info",
                      title: "Horário Indisponível",
                      text: "O horário que você havia selecionado foi preenchido ou expirou. Por favor, escolha um novo horário disponível.",
                      background: "#18181b",
                      color: "#fff",
                      confirmButtonColor: "#3b82f6",
                    });
                  }
                })
                .catch(() => {});
            }
          }
        } catch {
          // invalid storage, clear it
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
        if (selectedSlot && !res.slots.some((s) => s.startTime === selectedSlot.startTime && s.available)) {
          setSelectedSlot(null);
        }
      } catch (err: any) {
        setSlots([]);
        Swal.fire({
          icon: "error",
          title: "Erro",
          text: err.message || "Erro ao consultar horários disponíveis.",
          background: "#18181b",
          color: "#fff",
          confirmButtonColor: "#3b82f6",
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
    const nextPath = encodeURIComponent(`/empresa/${slug}?resume=true`);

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
        background: "#18181b",
        color: "#fff",
        confirmButtonColor: "#10b981",
      });
    } catch (err: unknown) {
      if (isApiError(err) && err.status === 409) {
        Swal.fire({
          icon: "warning",
          title: "Horário Ocupado",
          text: err.detail || err.title || "Este horário acabou de ser reservado por outro cliente. Por favor, escolha outro horário disponível.",
          background: "#18181b",
          color: "#fff",
          confirmButtonColor: "#3b82f6",
        });
        // Reload slots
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
          background: "#18181b",
          color: "#fff",
          confirmButtonColor: "#ef4444",
        });
      } else {
        const errorMsg = isApiError(err) ? (err.detail || err.title || err.message) : (err instanceof Error ? err.message : "Não foi possível confirmar o agendamento.");
        Swal.fire({
          icon: "error",
          title: "Erro no Agendamento",
          text: errorMsg,
          background: "#18181b",
          color: "#fff",
          confirmButtonColor: "#ef4444",
        });
      }
    } finally {
      setSubmitting(false);
    }
  }

  if (loadingOrg) {
    return (
      <div className="min-h-screen bg-zinc-950 flex items-center justify-center text-zinc-400">
        Carregando informações do estabelecimento...
      </div>
    );
  }

  if (errorOrg || !org) {
    return (
      <div className="min-h-screen bg-zinc-950 flex flex-col items-center justify-center p-4">
        <h1 className="text-2xl font-bold text-white mb-2">Estabelecimento não encontrado</h1>
        <p className="text-zinc-400 mb-6">{errorOrg || "A página solicitada não existe."}</p>
        <button
          onClick={() => router.push("/")}
          className="px-4 py-2 bg-zinc-800 hover:bg-zinc-700 text-white rounded-lg text-sm transition"
        >
          Voltar ao Início
        </button>
      </div>
    );
  }

  // Filter professionals that offer selected service
  const availableProfessionals = selectedService
    ? org.professionals.filter((p) => p.serviceIds.includes(selectedService.id))
    : [];

  const availableSlotsOnly = slots.filter((s) => s.available);

  return (
    <div className="min-h-screen bg-zinc-950 text-zinc-100 flex flex-col">
      {/* Cover / Header */}
      <header className="relative border-b border-zinc-800 bg-zinc-900/40">
        {org.coverUrl && (
          <div className="h-44 w-full overflow-hidden bg-zinc-900">
            <img src={org.coverUrl} alt="Capa" className="w-full h-full object-cover opacity-60" />
          </div>
        )}
        <div className="max-w-4xl mx-auto px-4 py-6 flex flex-col sm:flex-row items-center sm:items-start gap-4">
          {org.logoUrl ? (
            <img
              src={org.logoUrl}
              alt={org.name}
              className="w-20 h-20 rounded-2xl object-cover border-2 border-zinc-700 bg-zinc-800 shadow-lg -mt-10 sm:-mt-12 shrink-0"
            />
          ) : (
            <div className="w-20 h-20 rounded-2xl bg-zinc-800 border-2 border-zinc-700 flex items-center justify-center text-2xl font-bold text-white shadow-lg -mt-10 sm:-mt-12 shrink-0">
              {org.name.slice(0, 2).toUpperCase()}
            </div>
          )}
          <div className="text-center sm:text-left flex-1">
            <h1 className="text-2xl font-bold text-white">{org.name}</h1>
            {org.addressText && <p className="text-sm text-zinc-400 mt-1">{org.addressText}</p>}
            {org.contactPhone && (
              <p className="text-xs text-zinc-500 mt-0.5">Contato: {org.contactPhone}</p>
            )}
          </div>
          {userToken && (
            <div className="flex items-center gap-3">
              <button
                onClick={() => router.push("/meus-agendamentos")}
                className="px-3 py-1.5 rounded-lg border border-zinc-700 text-xs font-medium text-zinc-300 hover:text-white hover:bg-zinc-800 transition"
              >
                Meus Agendamentos
              </button>
            </div>
          )}
        </div>
      </header>

      {/* Main Booking Content */}
      <main className="max-w-4xl mx-auto w-full px-4 py-8 flex-1">
        {bookingSuccess ? (
          <div className="p-8 rounded-2xl border border-emerald-500/30 bg-emerald-950/20 text-center space-y-4">
            <div className="w-12 h-12 bg-emerald-500/20 text-emerald-400 rounded-full flex items-center justify-center mx-auto text-2xl">
              ✓
            </div>
            <h2 className="text-2xl font-bold text-white">Agendamento Confirmado!</h2>
            <p className="text-zinc-300 max-w-md mx-auto text-sm">
              Seu agendamento para <strong className="text-white">{bookingSuccess.serviceNameSnapshot}</strong> com{" "}
              <strong className="text-white">{selectedProfessional?.name}</strong> foi realizado com sucesso.
            </p>
            <div className="bg-zinc-900/80 p-4 rounded-xl max-w-sm mx-auto border border-zinc-800 text-sm space-y-2 text-left">
              <div>
                <span className="text-zinc-500 text-xs uppercase block">Data e Horário</span>
                <span className="text-white font-medium">
                  {formatDateSaoPaulo(bookingSuccess.startTime)} às {formatTimeSaoPaulo(bookingSuccess.startTime)}
                </span>
              </div>
              <div>
                <span className="text-zinc-500 text-xs uppercase block">Duração</span>
                <span className="text-white font-medium">{bookingSuccess.durationMinutesSnapshot} minutos</span>
              </div>
              <div>
                <span className="text-zinc-500 text-xs uppercase block">Valor</span>
                <span className="text-white font-medium">{formatMoney(bookingSuccess.priceCentsSnapshot)}</span>
              </div>
            </div>
            <div className="pt-4 flex flex-col sm:flex-row gap-3 justify-center">
              <button
                onClick={() => router.push("/meus-agendamentos")}
                className="px-6 py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white font-medium text-sm transition"
              >
                Ver Meus Agendamentos
              </button>
              <button
                onClick={() => {
                  setBookingSuccess(null);
                  setSelectedSlot(null);
                }}
                className="px-6 py-2.5 rounded-xl border border-zinc-700 bg-zinc-800 hover:bg-zinc-700 text-white font-medium text-sm transition"
              >
                Fazer Outro Agendamento
              </button>
            </div>
          </div>
        ) : (
          <div className="space-y-8">
            {/* Step 1: Services */}
            <section className="space-y-4">
              <div className="flex items-center gap-2">
                <span className="w-6 h-6 rounded-full bg-blue-600/30 text-blue-400 text-xs font-bold flex items-center justify-center">
                  1
                </span>
                <h2 className="text-lg font-semibold text-white">Escolha um Serviço</h2>
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                {org.services.map((service) => {
                  const isSelected = selectedService?.id === service.id;
                  return (
                    <button
                      key={service.id}
                      onClick={() => {
                        setSelectedService(service);
                        setSelectedProfessional(null);
                        setSelectedSlot(null);
                      }}
                      className={`text-left p-4 rounded-xl border transition flex flex-col justify-between ${
                        isSelected
                          ? "border-blue-500 bg-blue-950/20 ring-1 ring-blue-500/50"
                          : "border-zinc-800 bg-zinc-900/60 hover:border-zinc-700"
                      }`}
                    >
                      <div>
                        <div className="flex items-start justify-between gap-2">
                          <h3 className="font-semibold text-white text-base">{service.name}</h3>
                          <span className="text-sm font-medium text-emerald-400 shrink-0">
                            {formatMoney(service.priceCents)}
                          </span>
                        </div>
                        {service.description && (
                          <p className="text-xs text-zinc-400 mt-1 line-clamp-2">{service.description}</p>
                        )}
                      </div>
                      <div className="mt-3 flex items-center gap-2 text-xs text-zinc-500">
                        <span>⏱ {service.durationMinutes} min</span>
                      </div>
                    </button>
                  );
                })}
              </div>
            </section>

            {/* Step 2: Professional */}
            {selectedService && (
              <section className="space-y-4 pt-4 border-t border-zinc-800/80">
                <div className="flex items-center gap-2">
                  <span className="w-6 h-6 rounded-full bg-blue-600/30 text-blue-400 text-xs font-bold flex items-center justify-center">
                    2
                  </span>
                  <h2 className="text-lg font-semibold text-white">Escolha o Profissional</h2>
                </div>

                {availableProfessionals.length === 0 ? (
                  <p className="text-sm text-zinc-500">Nenhum profissional disponível para este serviço no momento.</p>
                ) : (
                  <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                    {availableProfessionals.map((prof) => {
                      const isSelected = selectedProfessional?.id === prof.id;
                      return (
                        <button
                          key={prof.id}
                          onClick={() => {
                            setSelectedProfessional(prof);
                            setSelectedSlot(null);
                          }}
                          className={`p-3 rounded-xl border transition flex items-center gap-3 text-left ${
                            isSelected
                              ? "border-blue-500 bg-blue-950/20 ring-1 ring-blue-500/50"
                              : "border-zinc-800 bg-zinc-900/60 hover:border-zinc-700"
                          }`}
                        >
                          {prof.avatarUrl ? (
                            <img src={prof.avatarUrl} alt={prof.name} className="w-10 h-10 rounded-full object-cover" />
                          ) : (
                            <div className="w-10 h-10 rounded-full bg-zinc-800 flex items-center justify-center text-sm font-semibold text-white">
                              {prof.name.slice(0, 1)}
                            </div>
                          )}
                          <div className="min-w-0">
                            <h3 className="text-sm font-medium text-white truncate">{prof.name}</h3>
                            {prof.bio && <p className="text-xs text-zinc-500 truncate">{prof.bio}</p>}
                          </div>
                        </button>
                      );
                    })}
                  </div>
                )}
              </section>
            )}

            {/* Step 3: Date & Slots */}
            {selectedService && selectedProfessional && (
              <section className="space-y-4 pt-4 border-t border-zinc-800/80">
                <div className="flex items-center gap-2">
                  <span className="w-6 h-6 rounded-full bg-blue-600/30 text-blue-400 text-xs font-bold flex items-center justify-center">
                    3
                  </span>
                  <h2 className="text-lg font-semibold text-white">Data e Horário</h2>
                </div>

                <div className="max-w-xs">
                  <label className="block text-xs font-medium text-zinc-400 mb-1.5">Selecione o Dia</label>
                  <input
                    type="date"
                    value={selectedDate}
                    onChange={(e) => {
                      setSelectedDate(e.target.value);
                      setSelectedSlot(null);
                    }}
                    min={new Date().toISOString().split("T")[0]}
                    className="w-full bg-zinc-900 border border-zinc-800 rounded-xl px-3 py-2 text-sm text-white focus:outline-none focus:border-blue-500"
                  />
                </div>

                {selectedDate && (
                  <div className="space-y-2 mt-4">
                    <span className="text-xs font-medium text-zinc-400 block">Horários Disponíveis</span>
                    {loadingSlots ? (
                      <p className="text-xs text-zinc-500">Buscando horários disponíveis...</p>
                    ) : availableSlotsOnly.length === 0 ? (
                      <p className="text-xs text-zinc-500">Nenhum horário disponível para esta data.</p>
                    ) : (
                      <div className="grid grid-cols-3 sm:grid-cols-6 gap-2">
                        {availableSlotsOnly.map((slot) => {
                          const isSelected = selectedSlot?.startTime === slot.startTime;
                          return (
                            <button
                              key={slot.startTime}
                              onClick={() => setSelectedSlot(slot)}
                              className={`py-2 px-3 text-sm font-medium rounded-lg border text-center transition ${
                                isSelected
                                  ? "border-blue-500 bg-blue-600 text-white"
                                  : "border-zinc-800 bg-zinc-900/80 text-zinc-300 hover:border-zinc-700 hover:text-white"
                              }`}
                            >
                              {formatTimeSaoPaulo(slot.startTime)}
                            </button>
                          );
                        })}
                      </div>
                    )}
                  </div>
                )}
              </section>
            )}

            {/* Step 4: Summary & Confirmation */}
            {selectedService && selectedProfessional && selectedSlot && (
              <section className="space-y-4 pt-6 border-t border-zinc-800/80">
                <div className="flex items-center gap-2">
                  <span className="w-6 h-6 rounded-full bg-blue-600/30 text-blue-400 text-xs font-bold flex items-center justify-center">
                    4
                  </span>
                  <h2 className="text-lg font-semibold text-white">Confirmação do Agendamento</h2>
                </div>

                <div className="p-4 rounded-xl bg-zinc-900/60 border border-zinc-800 space-y-3">
                  <div className="flex justify-between items-center text-sm">
                    <span className="text-zinc-400">Serviço:</span>
                    <span className="text-white font-medium">{selectedService.name}</span>
                  </div>
                  <div className="flex justify-between items-center text-sm">
                    <span className="text-zinc-400">Profissional:</span>
                    <span className="text-white font-medium">{selectedProfessional.name}</span>
                  </div>
                  <div className="flex justify-between items-center text-sm">
                    <span className="text-zinc-400">Data e Hora:</span>
                    <span className="text-white font-medium">
                      {formatDateSaoPaulo(selectedSlot.startTime)} às {formatTimeSaoPaulo(selectedSlot.startTime)}
                    </span>
                  </div>
                  <div className="flex justify-between items-center text-sm">
                    <span className="text-zinc-400">Valor Estimado:</span>
                    <span className="text-emerald-400 font-semibold">{formatMoney(selectedService.priceCents)}</span>
                  </div>

                  {/* Customer info & Phone */}
                  {userToken ? (
                    <div className="pt-3 border-t border-zinc-800/80 space-y-3">
                      <div className="text-xs text-zinc-400">
                        Agendando como: <strong className="text-zinc-200">{userName || userEmail}</strong>
                      </div>

                      {existingPhone ? (
                        <div className="text-xs text-zinc-400">
                          Telefone de contato: <span className="text-zinc-200">{existingPhone}</span>
                        </div>
                      ) : (
                        <div className="space-y-1">
                          <label className="block text-xs font-medium text-zinc-300">
                            Telefone para contato (WhatsApp) <span className="text-rose-400">*</span>
                          </label>
                          <input
                            type="tel"
                            placeholder="(11) 99999-9999"
                            value={phoneInput}
                            onChange={(e) => handlePhoneChange(e.target.value)}
                            className="w-full sm:max-w-xs bg-zinc-900 border border-zinc-700 rounded-lg px-3 py-2 text-sm text-white focus:outline-none focus:border-blue-500"
                          />
                          {phoneError && <p className="text-xs text-rose-400">{phoneError}</p>}
                        </div>
                      )}
                    </div>
                  ) : (
                    <div className="pt-3 border-t border-zinc-800/80 text-xs text-zinc-400">
                      Você precisará entrar com sua conta Google para confirmar este horário.
                    </div>
                  )}
                </div>

                <div className="pt-2">
                  {userToken ? (
                    <button
                      onClick={handleConfirmBooking}
                      disabled={submitting}
                      className="w-full sm:w-auto px-8 py-3 rounded-xl bg-blue-600 hover:bg-blue-500 disabled:opacity-50 text-white font-semibold text-sm transition"
                    >
                      {submitting ? "Confirmando..." : "Confirmar Agendamento"}
                    </button>
                  ) : (
                    <button
                      onClick={handleLoginToBook}
                      className="w-full sm:w-auto px-8 py-3 rounded-xl bg-blue-600 hover:bg-blue-500 text-white font-semibold text-sm transition flex items-center justify-center gap-2"
                    >
                      <span>Entrar com Google e Agendar</span>
                    </button>
                  )}
                </div>
              </section>
            )}
          </div>
        )}
      </main>
    </div>
  );
}
