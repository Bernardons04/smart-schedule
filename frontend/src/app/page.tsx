export default function HomePage() {
  return (
    <main className="flex-1 flex flex-col items-center justify-center p-6 text-center max-w-4xl mx-auto">
      <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full text-xs font-medium bg-emerald-500/10 text-emerald-400 border border-emerald-500/20 mb-6">
        <span className="w-2 h-2 rounded-full bg-emerald-400 animate-pulse"></span>
        Fase 1: Foundation em execução
      </div>

      <h1 className="text-4xl sm:text-5xl font-extrabold tracking-tight text-white mb-4">
        SmartSchedule
      </h1>

      <p className="text-lg text-zinc-400 max-w-2xl mb-8">
        Plataforma multi-tenant de agendamento online e gestão para empresas e profissionais autônomos.
      </p>

      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 w-full text-left">
        <div className="p-4 rounded-xl border border-zinc-800 bg-zinc-900/50">
          <h2 className="font-semibold text-zinc-200 mb-1">Backend</h2>
          <p className="text-sm text-zinc-400">Java 21, Spring Boot 4, Resource Server e PostgreSQL.</p>
        </div>
        <div className="p-4 rounded-xl border border-zinc-800 bg-zinc-900/50">
          <h2 className="font-semibold text-zinc-200 mb-1">Frontend</h2>
          <p className="text-sm text-zinc-400">Next.js 16, React 19, TypeScript e Tailwind CSS.</p>
        </div>
        <div className="p-4 rounded-xl border border-zinc-800 bg-zinc-900/50">
          <h2 className="font-semibold text-zinc-200 mb-1">Infraestrutura</h2>
          <p className="text-sm text-zinc-400">Supabase Auth, PostgreSQL, Vercel e Render.</p>
        </div>
      </div>
    </main>
  );
}
