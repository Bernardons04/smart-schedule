import React from "react";

export interface CardProps extends React.HTMLAttributes<HTMLDivElement> {
  padded?: boolean;
}

export function Card({ children, className = "", padded = true, ...props }: CardProps) {
  return (
    <div
      className={`bg-[var(--surface)] border border-[var(--line)] rounded-[10px] ${
        padded ? "p-5" : ""
      } ${className}`}
      {...props}
    >
      {children}
    </div>
  );
}
