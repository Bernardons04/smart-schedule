"use client";

import { useLayoutEffect } from "react";
import gsap from "gsap";
import { ScrollTrigger } from "gsap/ScrollTrigger";

gsap.registerPlugin(ScrollTrigger);

const all = (selector: string) => gsap.utils.toArray<HTMLElement>(selector);

function splitWords(el: HTMLElement) {
  const text = (el.textContent ?? "").trim();
  el.dataset.original = text;
  el.innerHTML = text
    .split(/\s+/)
    .map(
      (word) =>
        `<span class="inline-block overflow-hidden align-bottom" style="padding-bottom:.14em;margin-bottom:-.14em"><span data-w class="inline-block will-change-transform">${word}</span></span>`,
    )
    .join(" ");
  return Array.from(el.querySelectorAll<HTMLElement>("[data-w]"));
}

export function LandingMotion() {
  useLayoutEffect(() => {
    const curtain = document.querySelector<HTMLElement>("[data-curtain]");
    const root = document.documentElement;
    const mm = gsap.matchMedia();

    mm.add(
      {
        motion: "(prefers-reduced-motion: no-preference)",
        wide: "(min-width: 1024px)",
      },
      (ctx) => {
        const { motion, wide } = ctx.conditions as { motion: boolean; wide: boolean };

        if (!motion) {
          if (curtain) gsap.set(curtain, { display: "none" });
          return;
        }

        const splits: HTMLElement[] = [];
        const cleanups: Array<() => void> = [];
        const words = (el: HTMLElement) => {
          splits.push(el);
          return splitWords(el);
        };

        /* ---------- Abertura: cortina, régua, headline ---------- */
        const heroTitle = document.querySelector<HTMLElement>("[data-hero-title]");
        const heroWords = heroTitle ? words(heroTitle) : [];
        root.style.overflow = "hidden";

        gsap
          .timeline({
            defaults: { ease: "expo.out" },
            onComplete: () => {
              root.style.overflow = "";
              if (curtain) gsap.set(curtain, { display: "none" });
            },
          })
          .from("[data-curtain-word]", { yPercent: 110, duration: 0.9 })
          .from("[data-curtain-line]", { scaleX: 0, duration: 0.8, ease: "power3.inOut" }, "<0.2")
          .to(curtain, { yPercent: -100, duration: 1, ease: "expo.inOut" }, "+=0.25")
          .from("[data-tick]", { scaleX: 0, duration: 0.8, stagger: 0.03 }, "-=0.55")
          .from(heroWords, { yPercent: 115, duration: 1.1, stagger: 0.05 }, "-=0.7")
          .from("[data-hero-fade]", { y: 24, opacity: 0, duration: 0.9, stagger: 0.1 }, "-=0.7")
          .from("[data-nav]", { yPercent: -150, opacity: 0, duration: 0.8 }, "<");

        /* ---------- Hero: screenshot sobe com a rolagem ---------- */
        gsap.fromTo(
          "[data-hero-shot]",
          { y: 60 },
          {
            y: wide ? -70 : 0,
            ease: "none",
            scrollTrigger: { trigger: "[data-hero]", start: "top top", end: "bottom top", scrub: true },
          },
        );

        /* ---------- Títulos: revelação por palavras ---------- */
        all("[data-split]:not([data-hero-title])").forEach((el) => {
          gsap.from(words(el), {
            yPercent: 115,
            duration: 1,
            stagger: 0.04,
            ease: "expo.out",
            scrollTrigger: { trigger: el, start: "top 85%", once: true },
          });
        });

        /* ---------- Problemas riscados conforme a rolagem ---------- */
        all("[data-strike]").forEach((line) => {
          const item = line.closest("li");
          if (!item) return;
          gsap.fromTo(
            line,
            { scaleX: 0 },
            {
              scaleX: 1,
              ease: "none",
              scrollTrigger: { trigger: item, start: "top 65%", end: "top 40%", scrub: true },
            },
          );
          gsap.to(item, {
            opacity: 0.4,
            ease: "none",
            scrollTrigger: { trigger: item, start: "top 55%", end: "top 35%", scrub: true },
          });
        });

        /* ---------- Molduras dos screenshots: recorte que se abre ---------- */
        all("[data-frame]").forEach((frame) => {
          gsap.fromTo(
            frame,
            { clipPath: "inset(14% 10% 14% 10% round 10px)" },
            {
              clipPath: "inset(0% 0% 0% 0% round 10px)",
              ease: "none",
              scrollTrigger: { trigger: frame, start: "top 90%", end: "top 40%", scrub: true },
            },
          );
          const img = frame.querySelector("img");
          if (img) {
            gsap.fromTo(
              img,
              { scale: 1.18 },
              {
                scale: 1,
                ease: "none",
                scrollTrigger: { trigger: frame, start: "top bottom", end: "bottom top", scrub: true },
              },
            );
          }
        });

        /* ---------- Etapas do agendamento ---------- */
        all("[data-step]").forEach((step) => {
          ScrollTrigger.create({
            trigger: step,
            start: "top 62%",
            end: "bottom 62%",
            onToggle: (self) => step.toggleAttribute("data-active", self.isActive),
          });
        });

        /* ---------- Desktop: telefone fixo e profundidade ---------- */
        if (wide) {
          const scope = document.querySelector<HTMLElement>("[data-pin-scope]");
          const pin = document.querySelector<HTMLElement>("[data-pin]");
          if (scope && pin) {
            ScrollTrigger.create({
              trigger: scope,
              pin,
              pinSpacing: false,
              start: "top 12%",
              end: "bottom bottom",
            });
          }

          all("[data-speed]").forEach((el) => {
            const speed = parseFloat(el.dataset.speed ?? "0");
            gsap.fromTo(
              el,
              { y: speed * 90 },
              {
                y: -speed * 90,
                ease: "none",
                scrollTrigger: { trigger: el, start: "top bottom", end: "bottom top", scrub: true },
              },
            );
          });

          all("[data-magnetic]").forEach((el) => {
            const x = gsap.quickTo(el, "x", { duration: 0.4, ease: "power3" });
            const y = gsap.quickTo(el, "y", { duration: 0.4, ease: "power3" });
            const move = (e: PointerEvent) => {
              const r = el.getBoundingClientRect();
              x((e.clientX - (r.left + r.width / 2)) * 0.25);
              y((e.clientY - (r.top + r.height / 2)) * 0.25);
            };
            const leave = () => {
              x(0);
              y(0);
            };
            el.addEventListener("pointermove", move);
            el.addEventListener("pointerleave", leave);
            cleanups.push(() => {
              el.removeEventListener("pointermove", move);
              el.removeEventListener("pointerleave", leave);
            });
          });
        }

        /* ---------- Dois lados: os painéis se encontram ---------- */
        const from = (inset: string) => ({ clipPath: inset });
        const to = { clipPath: "inset(0% 0% 0% 0%)", ease: "none" };
        const trig = (el: string) => ({ trigger: el, start: "top 85%", end: "top 35%", scrub: true });
        gsap.fromTo("[data-side-l]", from(wide ? "inset(0% 100% 0% 0%)" : "inset(0% 0% 100% 0%)"), {
          ...to,
          scrollTrigger: trig("[data-side-l]"),
        });
        gsap.fromTo("[data-side-r]", from(wide ? "inset(0% 0% 0% 100%)" : "inset(0% 0% 100% 0%)"), {
          ...to,
          scrollTrigger: trig(wide ? "[data-side-l]" : "[data-side-r]"),
        });

        /* ---------- CTA final: régua se desenha ---------- */
        gsap.from("[data-end-tick]", {
          scaleX: 0,
          duration: 0.8,
          stagger: 0.03,
          ease: "expo.out",
          scrollTrigger: { trigger: "[data-end]", start: "top 70%", once: true },
        });

        return () => {
          root.style.overflow = "";
          cleanups.forEach((fn) => fn());
          splits.forEach((el) => {
            el.textContent = el.dataset.original ?? el.textContent;
          });
        };
      },
    );

    document.fonts?.ready.then(() => ScrollTrigger.refresh());

    return () => mm.revert();
  }, []);

  return null;
}