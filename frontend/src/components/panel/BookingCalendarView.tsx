"use client";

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
  return (
    <div className="relative border border-zinc-800 rounded-xl p-4 bg-zinc-900/40 fc-theme-smartschedule">
      {loading && (
        <div className="absolute inset-0 bg-zinc-950/60 z-20 flex items-center justify-center rounded-xl backdrop-blur-[1px]">
          <div className="flex items-center gap-2 px-4 py-2 bg-zinc-900 border border-zinc-800 rounded-lg text-xs font-medium text-zinc-300 shadow-lg">
            <span className="w-2.5 h-2.5 rounded-full bg-blue-500 animate-ping" />
            Carregando agenda...
          </div>
        </div>
      )}

      <FullCalendar
        plugins={[dayGridPlugin, timeGridPlugin, luxon3Plugin]}
        timeZone={SAO_PAULO_ZONE}
        initialView="timeGridWeek"
        headerToolbar={{
          left: "prev,next today",
          center: "title",
          right: "timeGridDay,timeGridWeek,dayGridMonth",
        }}
        buttonText={{
          today: "Hoje",
          day: "Dia",
          week: "Semana",
          month: "Mês",
        }}
        slotMinTime="06:00:00"
        slotMaxTime="23:00:00"
        slotDuration="00:30:00"
        allDaySlot={false}
        events={events}
        datesSet={onDatesSet}
        eventClick={onEventClick}
        height="auto"
        nowIndicator={true}
        locale="pt-br"
      />
    </div>
  );
}
