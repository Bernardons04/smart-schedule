import type { Metadata } from "next";
import Link from "next/link";
import { LandingMotion } from "@/components/landing/LandingMotion";
import NavUserMenu from "@/components/landing/NavUserMenu";
import { createClient } from "@/lib/supabase/server";

export const metadata: Metadata = {
  title: "SmartSchedule — Agendamento online e gestão para negócios de serviços",
  description:
    "Uma página própria para o cliente agendar e um painel para a equipe administrar agendamentos, profissionais, serviços e horários do seu negócio.",
  openGraph: {
    title: "SmartSchedule — Agendamento online e gestão para negócios de serviços",
    description:
      "Agendamentos, equipe, serviços e horários em um só lugar: página pública para o cliente e painel para quem atende.",
    type: "website",
    locale: "pt_BR",
  },
};

/* ---------- Componentes locais ---------- */

function Ruler({ attr, className = "" }: { attr: string; className?: string }) {
  const marks = Array.from({ length: 19 }, (_, i) => 540 + i * 30); // 09:00 a 18:00, de 30 em 30 min
  return (
    <div aria-hidden className={`flex flex-col justify-between ${className}`}>
      {marks.map((m) => {
        const full = m % 60 === 0;
        const now = m === 870; // 14:30
        const label = `${String(Math.floor(m / 60)).padStart(2, "0")}:${String(m % 60).padStart(2, "0")}`;
        return (
          <div key={m} className="flex items-center justify-end gap-2">
            {(full || now) && (
              <span
                className={`hidden text-[11px] tabular-nums md:block ${now ? "font-semibold text-accent" : "text-side-ink/60"}`}
              >
                {label}
              </span>
            )}
            <span
              {...{ [attr]: "" }}
              className={`block origin-right ${now ? "h-[2px] w-12 bg-accent" : `h-px bg-side-ink/40 ${full ? "w-8" : "w-4"}`}`}
            />
          </div>
        );
      })}
    </div>
  );
}

/** Espaço reservado para screenshot real. Quando `src` não for fornecido, exibe placeholder visual. */
function Shot({
  src,
  alt,
  width,
  height,
  ratio,
  tone = "light",
  framed = true,
  eager = false,
  className = "",
}: {
  src?: string;
  alt: string;
  width: number;
  height: number;
  ratio: string;
  tone?: "light" | "dark";
  framed?: boolean;
  eager?: boolean;
  className?: string;
}) {
  return (
    <div
      {...(framed ? { "data-frame": "" } : {})}
      className={`relative overflow-hidden rounded-[10px] border ${
        tone === "dark" ? "border-side-line bg-side" : "border-line bg-brand-soft"
      } ${ratio} ${className}`}
    >
      {src ? (
        // eslint-disable-next-line @next/next/no-img-element
        <img
          src={src}
          alt={alt}
          width={width}
          height={height}
          loading={eager ? "eager" : "lazy"}
          decoding="async"
          className="absolute inset-0 h-full w-full object-cover object-top text-transparent"
        />
      ) : (
        <div
          aria-hidden
          className="absolute inset-0 h-full w-full"
        />
      )}
    </div>
  );
}

const btnPrimary =
  "inline-flex items-center justify-center rounded-[6px] bg-accent px-6 py-3.5 text-[15px] font-semibold text-[#2B0F07] transition hover:brightness-95";
const h2 =
  "text-[clamp(2rem,5vw,4.25rem)] font-extrabold leading-[1.02] tracking-[-0.035em]";
const wrap = "mx-auto w-full max-w-7xl px-5 sm:px-8 lg:px-12";

/* ---------- Página ---------- */

export default async function HomePage() {
  const supabase = await createClient();
  const {
    data: { user },
  } = await supabase.auth.getUser();

  return (
    <>
      <noscript>
        <style>{`[data-curtain]{display:none!important}`}</style>
      </noscript>
      <LandingMotion />

      {/* Cortina de abertura */}
      <div
        data-curtain
        aria-hidden
        className="fixed inset-0 z-50 grid place-items-center bg-brand text-side-ink"
      >
        <div className="flex flex-col items-center gap-4">
          <span className="block overflow-hidden">
            <span data-curtain-word className="block text-3xl font-extrabold tracking-[-0.03em] sm:text-5xl">
              SmartSchedule
            </span>
          </span>
          <span data-curtain-line className="block h-px w-40 origin-left bg-accent" />
        </div>
      </div>

      {/* Navegação */}
      <header
        data-nav
        className="fixed left-1/2 top-4 z-40 flex w-[calc(100%-2rem)] max-w-4xl -translate-x-1/2 items-center justify-between rounded-full border border-side-line bg-brand/90 p-1.5 pl-5 pr-1.5 text-side-ink backdrop-blur"
      >
        <Link href="/" className="shrink-0 text-[15px] font-bold tracking-[-0.02em]">
          SmartSchedule
        </Link>
        <nav
          aria-label="Seções"
          className="absolute left-1/2 hidden -translate-x-1/2 items-center gap-1 md:flex"
        >
          {[
            ["#agendamento", "Agendamento"],
            ["#operacao", "Operação"],
            ["#equipe", "Equipe e serviços"],
          ].map(([href, label]) => (
            <a
              key={href}
              href={href}
              className="rounded-full text-nowrap px-3 py-2 text-[14px] text-side-ink/80 transition hover:text-side-ink"
            >
              {label}
            </a>
          ))}
        </nav>
        <div className="shrink-0">
          <NavUserMenu user={user} />
        </div>
      </header>

      <main data-custom-scrollbar className="flex-1 bg-bg">
        {/* ===== 1. HERO ===== */}
        <section data-hero aria-labelledby="hero-title" className="relative overflow-hidden bg-brand text-side-ink">
          <Ruler attr="data-tick" className="absolute bottom-40 right-3 top-28 sm:right-8 lg:right-12" />
          <div className={`${wrap} pt-36 lg:pt-44`}>
            <h1
              id="hero-title"
              data-split
              data-hero-title
              className="max-w-5xl pr-10 text-[clamp(2.6rem,7.4vw,7rem)] font-extrabold leading-[0.95] tracking-[-0.045em] md:pr-24"
            >
              Cada atendimento no seu horário. Cada horário no seu lugar.
            </h1>
            <p data-hero-fade className="mt-8 max-w-xl pr-10 text-[17px] leading-relaxed text-side-ink/80 md:pr-24">
              Uma página para o cliente agendar. Um painel para a equipe conduzir o dia. Tudo no SmartSchedule.
            </p>
            <div data-hero-fade className="mt-10 flex flex-wrap items-center gap-4">
              <Link href="/panel" data-magnetic className={btnPrimary}>
                Criar a minha organização
              </Link>
              <a
                href="#agendamento"
                className="rounded-[6px] border border-side-ink/30 px-6 py-3.5 text-[15px] font-semibold transition hover:border-side-ink/70"
              >
                Ver como funciona
              </a>
            </div>
          </div>

          <div data-hero-fade className={`${wrap} mt-20 pr-10 sm:pr-8 md:pr-24 lg:pr-12`}>
            <div data-hero-shot className="mx-auto max-w-6xl">
              <Shot
                src="/images/landing/dashboard-overview.png"
                framed={false}
                eager
                tone="dark"
                ratio="aspect-[16/9]"
                width={1600}
                height={1000}
                alt="Dashboard administrativo do SmartSchedule com visão geral da operação."
                className="rounded-b-none border-b-0"
              />
            </div>
          </div>
        </section>

        {/* ===== 2. PROBLEMA E TRANSFORMAÇÃO ===== */}
        <section aria-labelledby="problema-title" className="py-28 lg:py-40">
          <div className={`${wrap} grid gap-16 lg:grid-cols-[1fr_1.1fr] lg:gap-24`}>
            <div>
              <h2 id="problema-title" data-split className={`${h2} lg:sticky lg:top-32`}>
                A rotina de quem atende não precisa se espalhar por vários lugares.
              </h2>
            </div>
            <ul className="flex flex-col">
              {[
                "Agendamentos desorganizados",
                "Dificuldade para ver a agenda de toda a equipe",
                "Informações sem um lugar central",
                "Serviços, profissionais e horários controlados de forma dispersa",
                "Marcar horário pouco prático para o cliente",
              ].map((text) => (
                <li key={text} className="border-t border-line py-7 text-[clamp(1.2rem,2.2vw,1.75rem)] font-semibold leading-snug tracking-[-0.02em] last:border-b">
                  <span className="relative inline">
                    {text}
                    <span
                      data-strike
                      aria-hidden
                      className="absolute left-0 top-1/2 h-[2px] w-full origin-left bg-accent"
                    />
                  </span>
                </li>
              ))}
            </ul>
          </div>
          <div className={`${wrap} mt-24 lg:mt-36`}>
            <p data-split className="max-w-4xl text-[clamp(1.5rem,3.4vw,2.75rem)] font-bold leading-[1.15] tracking-[-0.03em] text-brand-text">
              No SmartSchedule, isso vira uma operação só: a página que o cliente usa para agendar e o painel que a equipe usa para atender.
            </p>
          </div>
        </section>

        {/* ===== 3. AGENDAMENTO ONLINE ===== */}
        <section id="agendamento" aria-labelledby="agendamento-title" className="bg-brand-soft py-28 lg:py-40">
          <div data-pin-scope className={`${wrap} grid gap-16 lg:grid-cols-2 lg:gap-24`}>
            <div className="order-2 lg:order-1">
              <h2 id="agendamento-title" data-split className={h2}>
                O seu negócio, com página e endereço próprios.
              </h2>
              <p className="mt-6 max-w-lg text-[17px] leading-relaxed text-muted">
                Cada organização tem uma página pública personalizada. O cliente conhece o estabelecimento, escolhe quem vai atendê-lo e agenda sem precisar ligar.
              </p>
              <ol className="mt-14 flex flex-col gap-10">
                {[
                  ["Conhece o estabelecimento", "Informações, serviços e equipe reunidos em uma única página."],
                  ["Escolhe serviço e profissional", "Cada profissional aparece com os serviços que realmente realiza."],
                  ["Vê só horários que cabem", "A disponibilidade considera a duração do serviço escolhido e a agenda do profissional."],
                  ["Confirma com a conta Google", "Quem ainda não entrou faz o login e continua de onde parou. Depois, acompanha tudo em Meus agendamentos."],
                ].map(([title, text], i) => (
                  <li
                    key={title}
                    data-step
                    className="grid grid-cols-[2.5rem_1fr] gap-4 opacity-40 transition-opacity duration-500 data-[active]:opacity-100"
                  >
                    <span className="pt-0.5 text-[15px] font-bold tabular-nums text-brand-text">{i + 1}</span>
                    <div>
                      <h3 className="text-xl font-bold tracking-[-0.02em]">{title}</h3>
                      <p className="mt-1 max-w-md text-muted">{text}</p>
                    </div>
                  </li>
                ))}
              </ol>
              <p className="mt-12 max-w-md border-l-2 border-accent pl-4 text-muted">
                O cliente cancela pelo próprio painel, dentro da antecedência mínima que a organização define.
              </p>
            </div>

            <div className="order-1 flex justify-center lg:order-2 lg:justify-end">
              <div data-pin className="self-start">
                <Shot
                  src="/images/landing/public-booking-page.png"
                  ratio="aspect-[9/19]"
                  width={780}
                  height={1650}
                  className="h-[min(72vh,620px)] rounded-[28px]"
                  alt="Página pública de agendamento do SmartSchedule com informações do estabelecimento, serviços, profissionais e horários disponíveis."
                />
              </div>
            </div>
          </div>
        </section>

        {/* ===== 4. CONTROLE DA OPERAÇÃO ===== */}
        <section id="operacao" aria-labelledby="operacao-title" className="overflow-hidden bg-brand py-28 text-side-ink lg:py-40">
          <div className={wrap}>
            <div className="grid gap-10 lg:grid-cols-[1.2fr_1fr] lg:items-end lg:gap-24">
              <h2 id="operacao-title" data-split className={h2}>
                A agenda inteira, de um só olhar.
              </h2>
              <p className="max-w-md text-[17px] leading-relaxed text-side-ink/80">
                O painel reúne os atendimentos da organização. Filtre por data e por profissional e acompanhe cada agendamento do início ao fim.
              </p>
            </div>

            <div data-speed="0.25" className="mt-16 lg:mt-24">
              <Shot
                src="/images/landing/appointments-management.png"
                tone="dark"
                width={1901}
                height={1079}
                ratio="aspect-[1901/1079]"
                alt="Tela de gestão de agendamentos do SmartSchedule com calendário e lista de atendimentos."
              />
            </div>

            <div className="mt-20 grid gap-12 lg:grid-cols-3 lg:gap-16">
              <div>
                <h3 className="text-xl font-bold tracking-[-0.02em]">Cada atendimento tem um destino</h3>
                <p className="mt-2 text-side-ink/80">
                  Um agendamento confirmado termina como concluído, ausência ou cancelamento. Quem atende registra o desfecho e o histórico fica preservado.
                </p>
              </div>
              <div>
                <h3 className="text-xl font-bold tracking-[-0.02em]">Nada fica esquecido</h3>
                <p className="mt-2 text-side-ink/80">
                  Atendimentos que já passaram e ainda não foram fechados aparecem como pendentes. Só os concluídos entram na receita estimada.
                </p>
              </div>
              <div>
                <h3 className="text-xl font-bold tracking-[-0.02em]">Cada um vê o que é seu</h3>
                <p className="mt-2 text-side-ink/80">
                  O proprietário acompanha toda a organização. O colaborador enxerga apenas os próprios atendimentos.
                </p>
              </div>
            </div>
          </div>
        </section>

        {/* ===== 5 e 6. EQUIPE E SERVIÇOS ===== */}
        <section id="equipe" aria-labelledby="equipe-title" className="py-28 lg:py-40">
          <div className={wrap}>
            <div className="grid gap-14 lg:grid-cols-[1fr_1.15fr] lg:gap-24">
              <div>
                <h2 id="equipe-title" data-split className={h2}>
                  Equipe e serviços, cada um no seu lugar.
                </h2>
                <dl className="mt-14 flex flex-col">
                  {[
                    ["Acesso não é o mesmo que atender", "Dar acesso a alguém não a coloca na página pública. A pessoa só recebe agendamentos quando está ativa, com serviços e horários definidos."],
                    ["Horários e folgas", "Cada profissional configura a própria grade de atendimento e bloqueia os períodos em que não estará disponível."],
                    ["Dois papéis, responsabilidades claras", "O proprietário administra a organização. O colaborador cuida do próprio perfil, dos horários e dos atendimentos."],
                    ["Catálogo de serviços", "Nome, preço e duração de cada serviço, e a definição de quais profissionais podem realizá-lo."],
                  ].map(([term, desc]) => (
                    <div key={term} className="border-t border-line py-6 last:border-b">
                      <dt className="text-lg font-bold tracking-[-0.02em]">{term}</dt>
                      <dd className="mt-1 max-w-md text-muted">{desc}</dd>
                    </div>
                  ))}
                </dl>
              </div>

              <div className="flex flex-col gap-10 lg:gap-16">
                <div data-speed="0.15">
                  <Shot
                    src="/images/landing/team-management.png"
                    ratio="aspect-[16/10]"
                    width={1600}
                    height={1000}
                    alt="Tela de gestão da equipe do SmartSchedule com profissionais, colaboradores e ações administrativas."
                  />
                </div>
                <div data-speed="0.35" className="lg:w-[82%] lg:self-end">
                  <Shot
                    src="/images/landing/services-management.png"
                    ratio="aspect-[4/3]"
                    width={1200}
                    height={900}
                    alt="Tela de gestão de serviços do SmartSchedule com catálogo, preços e duração dos atendimentos."
                  />
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* ===== 7. OS DOIS LADOS ===== */}
        <section aria-labelledby="lados-title" className="pb-28 lg:pb-40">
          <div className={wrap}>
            <h2 id="lados-title" data-split className={`${h2} max-w-4xl`}>
              Os mesmos horários, vistos dos dois lados.
            </h2>
            <div data-sides className="mt-16 grid gap-4 lg:grid-cols-2">
              <div data-side-l className="rounded-[10px] bg-brand-soft p-8 text-brand-text lg:p-12">
                <h3 className="text-[clamp(1.5rem,3vw,2.25rem)] font-extrabold tracking-[-0.03em]">Para quem agenda</h3>
                <p className="mt-4 max-w-sm text-[17px] leading-relaxed text-ink/80">
                  Entra na página do estabelecimento, escolhe e agenda. Depois acompanha tudo em Meus agendamentos e cancela dentro da regra definida pela organização.
                </p>
              </div>
              <div data-side-r className="rounded-[10px] bg-brand p-8 text-side-ink lg:p-12">
                <h3 className="text-[clamp(1.5rem,3vw,2.25rem)] font-extrabold tracking-[-0.03em]">Para quem atende</h3>
                <p className="mt-4 max-w-sm text-[17px] leading-relaxed text-side-ink/80">
                  Abre o painel e vê o dia. Conclui atendimentos, registra ausências e mantém a agenda em ordem, sem perder o histórico.
                </p>
              </div>
            </div>
          </div>
        </section>

        {/* ===== 8. CTA FINAL ===== */}
        <section data-end aria-labelledby="cta-title" className="relative overflow-hidden bg-brand py-32 text-side-ink lg:py-44">
          <Ruler attr="data-end-tick" className="absolute bottom-16 right-3 top-16 sm:right-8 lg:right-12" />
          <div className={`${wrap} pr-12 md:pr-28`}>
            <h2 id="cta-title" data-split className="max-w-4xl text-[clamp(2.4rem,6.6vw,6rem)] font-extrabold leading-[0.98] tracking-[-0.04em]">
              Hoje é um bom dia para organizar a agenda.
            </h2>
            <p className="mt-8 max-w-lg text-[17px] leading-relaxed text-side-ink/80">
              Crie a sua organização e comece pelo painel: serviços, equipe, horários e a sua página de agendamento.
            </p>
            <Link href="/panel" data-magnetic className={`${btnPrimary} mt-10`}>
              Criar a minha organização
            </Link>
          </div>
        </section>
      </main>

      {/* ===== FOOTER ===== */}
      <footer className="border-t border-side-line bg-brand text-side-ink">
        <div className={`${wrap} flex flex-col gap-10 py-12 md:flex-row md:items-start md:justify-between`}>
          <div>
            <p className="text-xl font-extrabold tracking-[-0.03em]">SmartSchedule</p>
            <p className="mt-2 max-w-xs text-[14px] text-side-ink/70">
              Agendamento online e gestão para negócios de serviços.
            </p>
          </div>
          <nav aria-label="Rodapé" className="grid grid-cols-2 gap-x-16 gap-y-3 text-[14px]">
            <a href="#agendamento" className="text-side-ink/80 hover:text-side-ink">Agendamento</a>
            <Link href="/panel" className="text-side-ink/80 hover:text-side-ink">Acessar painel</Link>
            <a href="#operacao" className="text-side-ink/80 hover:text-side-ink">Operação</a>
            <Link href="/meus-agendamentos" className="text-side-ink/80 hover:text-side-ink">Meus agendamentos</Link>
            <a href="#equipe" className="text-side-ink/80 hover:text-side-ink">Equipe e serviços</a>
          </nav>
        </div>
        <div className="border-t border-side-line">
          <p className={`${wrap} py-5 text-[12px] text-side-ink/60`}>
            © {new Date().getFullYear()} SmartSchedule. Projeto de portfólio.
          </p>
        </div>
      </footer>
    </>
  );
}