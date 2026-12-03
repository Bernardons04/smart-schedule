export default function PanelLoading() {
  return (
    <main className="flex-1 flex flex-col items-center justify-center p-6 md:p-12">
      <div className="w-full max-w-4xl space-y-8 animate-pulse">
        {/* Header Skeleton */}
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 pb-6 border-b border-[var(--line)]">
          <div className="space-y-2">
            <div className="h-6 w-36 rounded bg-[var(--line)]" />
            <div className="h-8 w-56 rounded bg-[var(--line)]" />
            <div className="h-4 w-72 max-w-full rounded bg-[var(--line)]/70" />
          </div>

          <div className="h-10 w-44 rounded-lg bg-[var(--line)] self-start sm:self-auto" />
        </div>

        {/* Organizations Cards Grid Skeleton */}
        <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
          {[0, 1].map((idx) => (
            <div
              key={idx}
              className="rounded-xl border border-[var(--line)] bg-[var(--surface)] p-6 space-y-5"
            >
              <div className="flex items-start justify-between gap-3">
                <div className="flex items-center gap-3">
                  <div className="h-11 w-11 rounded-lg bg-[var(--line)] shrink-0" />
                  <div className="space-y-2">
                    <div className="h-5 w-40 rounded bg-[var(--line)]" />
                    <div className="h-3.5 w-24 rounded bg-[var(--line)]/70" />
                  </div>
                </div>
                <div className="h-6 w-20 rounded-full bg-[var(--line)]/80" />
              </div>

              <div className="space-y-2 pt-2">
                <div className="h-4 w-48 rounded bg-[var(--line)]/70" />
                <div className="h-4 w-36 rounded bg-[var(--line)]/70" />
              </div>

              <div className="flex items-center justify-between pt-3 border-t border-[var(--line)]">
                <div className="h-4 w-28 rounded bg-[var(--line)]/70" />
                <div className="h-9 w-32 rounded-lg bg-[var(--line)]" />
              </div>
            </div>
          ))}
        </div>
      </div>
    </main>
  );
}
