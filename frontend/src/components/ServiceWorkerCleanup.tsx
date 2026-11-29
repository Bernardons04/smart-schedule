"use client";

import { useEffect } from "react";

function isSmartScheduleWorker(worker: ServiceWorker | null): boolean {
  if (!worker || !worker.scriptURL) return false;
  try {
    const url = new URL(worker.scriptURL);
    return (
      url.origin === window.location.origin &&
      url.pathname === "/sw.js"
    );
  } catch {
    return false;
  }
}

export function ServiceWorkerCleanup() {
  useEffect(() => {
    if (typeof window === "undefined") return;

    if ("serviceWorker" in navigator && typeof navigator.serviceWorker.getRegistrations === "function") {
      navigator.serviceWorker
        .getRegistrations()
        .then((registrations) => {
          for (const reg of registrations) {
            const isSmartSchedule =
              isSmartScheduleWorker(reg.active) ||
              isSmartScheduleWorker(reg.waiting) ||
              isSmartScheduleWorker(reg.installing);

            if (isSmartSchedule) {
              reg.unregister().catch(() => {});
            }
          }
        })
        .catch(() => {});
    }

    if (typeof window.caches !== "undefined" && typeof window.caches.keys === "function") {
      window.caches
        .keys()
        .then((keys) => {
          for (const key of keys) {
            if (key.startsWith("smartschedule-")) {
              window.caches.delete(key).catch(() => {});
            }
          }
        })
        .catch(() => {});
    }
  }, []);

  return null;
}
