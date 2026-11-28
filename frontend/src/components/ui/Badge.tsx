import React from "react";

export type BadgeVariant = "brand" | "ok" | "bad" | "warn" | "idle";

export interface BadgeProps extends React.HTMLAttributes<HTMLSpanElement> {
  variant?: BadgeVariant;
  dot?: boolean;
}

export function Badge({
  children,
  variant = "brand",
  dot = false,
  className = "",
  ...props
}: BadgeProps) {
  const variantStyles = {
    brand: "bg-[var(--brand-soft)] text-[var(--brand-text)]",
    ok: "bg-[#2E9E6B]/15 text-[var(--ok)]",
    bad: "bg-[#C8453B]/15 text-[var(--bad)]",
    warn: "bg-[#F2765A]/20 text-[var(--accent-ink)]",
    idle: "bg-[var(--line)] text-[var(--muted)]",
  }[variant];

  return (
    <span
      className={`inline-flex items-center gap-1.5 px-2 py-0.5 rounded-[6px] text-xs font-semibold select-none ${variantStyles} ${className}`}
      {...props}
    >
      {dot && (
        <span
          className="w-1.5 h-1.5 rounded-full bg-current"
          aria-hidden="true"
        />
      )}
      {children}
    </span>
  );
}
