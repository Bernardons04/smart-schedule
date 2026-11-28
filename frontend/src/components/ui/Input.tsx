import React from "react";

export interface InputProps extends React.InputHTMLAttributes<HTMLInputElement> {
  error?: string;
  label?: string;
}

export const Input = React.forwardRef<HTMLInputElement, InputProps>(
  ({ className = "", error, label, id, ...props }, ref) => {
    return (
      <div className="w-full">
        {label && (
          <label
            htmlFor={id}
            className="block text-xs font-semibold text-[var(--muted)] mb-1"
          >
            {label}
          </label>
        )}
        <input
          id={id}
          ref={ref}
          className={`w-full bg-[var(--surface)] border border-[var(--line)] rounded-[6px] px-3 py-2 text-sm text-[var(--ink)] placeholder:text-[var(--muted)] focus-visible:outline-2 focus-visible:outline-[var(--accent)] focus-visible:outline-offset-2 disabled:bg-gray-100 disabled:cursor-not-allowed ${
            error ? "border-[var(--bad)]" : ""
          } ${className}`}
          {...props}
        />
        {error && <p className="text-xs text-[var(--bad)] mt-1">{error}</p>}
      </div>
    );
  }
);

Input.displayName = "Input";
