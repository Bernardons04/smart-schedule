"use client";

import { useEffect } from "react";

export function ServiceWorkerRegister() {
  useEffect(() => {
    if (
      typeof window !== "undefined" &&
      "serviceWorker" in navigator &&
      (window.location.protocol === "https:" ||
        window.location.hostname === "localhost" ||
        window.location.hostname === "127.0.0.1")
    ) {
      navigator.serviceWorker
        .register("/sw.js", { scope: "/" })
        .then((registration) => {
          registration.onupdatefound = () => {
            const installingWorker = registration.installing;
            if (installingWorker) {
              installingWorker.onstatechange = () => {
                if (installingWorker.state === "installed" && navigator.serviceWorker.controller) {
                  // New content is available; will be used on next page load
                  console.info("[SmartSchedule] Nova versão do Service Worker instalada.");
                }
              };
            }
          };
        })
        .catch((error) => {
          console.warn("[SmartSchedule] Falha ao registrar Service Worker:", error);
        });
    }
  }, []);

  return null;
}
