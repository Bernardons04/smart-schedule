"use client";

import { useEffect, useState } from "react";
import FullCalendar from "@fullcalendar/react";
import dayGridPlugin from "@fullcalendar/daygrid";
import timeGridPlugin from "@fullcalendar/timegrid";
import luxon3Plugin from "@fullcalendar/luxon3";
import type { EventInput, DatesSetArg, EventClickArg } from "@fullcalendar/core";
import { SAO_PAULO_ZONE } from "@/lib/calendarEvents";

export interface BookingCalendarViewProps {
  events: EventInput[];
  loading: boolean;
  onDatesSet: (arg: DatesSetArg) => void;
  onEventClick?: (arg: EventClickArg) => void;
}

export function BookingCalendarView({
  events,
  loading,
  onDatesSet,
  onEventClick,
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

  return (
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
          right: isMobile ? "" : "timeGridWeek,timeGridDay",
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
        nowIndicator={true}
        events={events}
        datesSet={onDatesSet}
        eventClick={onEventClick}
        height="auto"
        locale="pt-br"
      />
    </div>
  );
}
