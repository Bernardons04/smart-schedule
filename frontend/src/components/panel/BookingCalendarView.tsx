"use client";

import { useEffect, useState } from "react";
import FullCalendar from "@fullcalendar/react";
import dayGridPlugin from "@fullcalendar/daygrid";
import timeGridPlugin from "@fullcalendar/timegrid";
import luxon3Plugin from "@fullcalendar/luxon3";
import type { EventInput, DatesSetArg, EventClickArg, EventContentArg } from "@fullcalendar/core";
import { SAO_PAULO_ZONE, getProfessionalColor } from "@/lib/calendarEvents";
import type { Professional } from "@/lib/api/professionals";

export interface BookingCalendarViewProps {
  events: EventInput[];
  loading: boolean;
  onDatesSet: (arg: DatesSetArg) => void;
  onEventClick?: (arg: EventClickArg) => void;
  professionals?: Professional[];
}

export function BookingCalendarView({
  events,
  loading,
  onDatesSet,
  onEventClick,
  professionals = [],
}: BookingCalendarViewProps) {
  const [isMobile, setIsMobile] = useState(false);

  useEffect(() => {
    const checkMobile = () => {
      setIsMobile(window.innerWidth < 768);
    };
    checkMobile();
    window.addEventListener("resize", checkMobile);
    return () => window.removeEventListener("resize", checkMobile);
  }, []);

  function renderEventContent(eventInfo: EventContentArg) {
    const ext = eventInfo.event.extendedProps;
    const isMonthView = eventInfo.view.type === "dayGridMonth";

    if (ext?.type === "booking" && ext.booking) {
      const b = ext.booking;
      const isPending = b.pendingCompletion;

      if (isMonthView) {
        return (
          <div className="flex items-center gap-1.5 w-full overflow-hidden leading-tight py-0.5 px-1 select-none text-xs">
            {isPending && <span className="text-[10px] flex-shrink-0">⚠️</span>}
            <span className="font-semibold truncate">{b.customerName}</span>
            <span className="opacity-75 truncate text-[11px] font-normal">• {b.serviceName}</span>
          </div>
        );
      }

      return (
        <div className="flex flex-col w-full justify-start overflow-visible leading-tight p-1 select-none">
          <div className="flex items-center gap-1 font-semibold text-xs leading-tight">
            {isPending && <span className="text-[11px] flex-shrink-0">⚠️</span>}
            <span className="break-words font-semibold">{b.customerName}</span>
          </div>
          <div className="text-[11px] opacity-90 break-words mt-0.5 font-normal leading-tight">
            {b.serviceName}
          </div>
        </div>
      );
    }

    if (ext?.type === "timeOff") {
      const profName = ext.professionalName || "";
      const reason = ext.timeOff?.reason ? `(${ext.timeOff.reason})` : "Bloqueio";

      if (isMonthView) {
        return (
          <div className="flex items-center gap-1.5 w-full overflow-hidden leading-tight py-0.5 px-1 select-none text-xs">
            <span className="font-semibold truncate">{profName ? `${profName}` : "Bloqueio"}</span>
            {profName && <span className="opacity-75 truncate text-[11px] font-normal">• {reason}</span>}
          </div>
        );
      }

      return (
        <div className="flex flex-col w-full justify-start overflow-visible leading-tight p-1 select-none">
          <div className="font-semibold text-xs leading-tight break-words">
            {profName ? `${profName}` : "Bloqueio"}
          </div>
          <div className="text-[11px] opacity-80 break-words mt-0.5 font-normal leading-tight">
            {profName ? reason : ""}
          </div>
        </div>
      );
    }

    return (
      <div className="text-xs font-medium p-1 break-words">
        {eventInfo.event.title}
      </div>
    );
  }

  return (
    <div className="space-y-3">
      {/* Legenda de profissionais inspirada na referência */}
      {professionals.length > 0 && (
        <div className="flex items-center gap-4 flex-wrap px-1">
          {professionals.map((prof, idx) => {
            const color = getProfessionalColor(prof.id, idx);
            return (
              <div key={prof.id} className="flex items-center gap-2">
                <span
                  className="w-2.5 h-2.5 rounded-full shadow-xs flex-shrink-0"
                  style={{ backgroundColor: color.bg }}
                />
                <span className="text-xs font-semibold text-[var(--ink)]">
                  {prof.name}
                </span>
              </div>
            );
          })}
        </div>
      )}

      <div className="relative border border-[var(--line)] rounded-[10px] p-2 sm:p-4 bg-[var(--surface)] fc-theme-smartschedule overflow-x-auto">
        {loading && (
          <div className="absolute inset-0 bg-white/70 z-20 flex items-center justify-center rounded-[10px] backdrop-blur-[1px]">
            <div className="flex items-center gap-2 px-3.5 py-2 bg-[var(--surface)] border border-[var(--line)] rounded-[6px] text-xs font-semibold text-[var(--ink)] shadow-md">
              <span className="w-2 h-2 rounded-full bg-[var(--accent)] animate-ping" />
              Carregando agenda...
            </div>
          </div>
        )}

        <FullCalendar
          plugins={[dayGridPlugin, timeGridPlugin, luxon3Plugin]}
          timeZone={SAO_PAULO_ZONE}
          initialView={isMobile ? "timeGridDay" : "timeGridWeek"}
          key={isMobile ? "calendar-mobile" : "calendar-desktop"}
          headerToolbar={{
            left: "prev,today,next",
            center: "title",
            right: isMobile ? "timeGridDay,timeGridWeek" : "dayGridMonth,timeGridWeek,timeGridDay",
          }}
          buttonText={{
            today: "Hoje",
            month: "Mês",
            week: "Semana",
            day: "Dia",
          }}
          slotMinTime="07:00:00"
          slotMaxTime="22:00:00"
          allDaySlot={false}
          slotDuration="00:30:00"
          slotLabelInterval="01:00:00"
          eventMinHeight={46}
          nowIndicator={true}
          events={events}
          eventContent={renderEventContent}
          datesSet={onDatesSet}
          eventClick={onEventClick}
          height="auto"
          locale="pt-br"
        />
      </div>
    </div>
  );
}
