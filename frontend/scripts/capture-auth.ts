/**
 * capture-auth.ts
 *
 * Script standalone CDP (Chrome DevTools Protocol) para captura ética de sessão autenticada.
 * Usa apenas APIs nativas do Node 22 (http, https, fs, path, URL, WebSocket global).
 * SEM dependências externas além das já instaladas no projeto.
 *
 * FLUXO:
 *  1. O usuário inicia o Chrome real via `npm run test:e2e:open-chrome`.
 *  2. O usuário faz login Google manualmente (sem automação, sem flags de evasão).
 *  3. Este script conecta ao Chrome via CDP (127.0.0.1:9222 apenas), extrai a sessão,
 *     sanitiza cookies (somente localhost), valida projeto Supabase DEV e papel OWNER,
 *     e grava frontend/.auth/owner.json atomicamente.
 *
 * SEGURANÇA:
 *  - Conexão CDP exclusivamente via 127.0.0.1:9222 (nunca remota).
 *  - Nenhum cookie de google.com, accounts.google.com ou outros domínios é exportado.
 *  - Apenas cookies e localStorage de `localhost` / `127.0.0.1` são preservados.
 *  - Validação obrigatória do projeto Supabase DEV (mvdnidcyofoptzgkwurx).
 *  - Validação obrigatória de papel OWNER via chamada real à API do backend.
 *  - Escrita atômica: owner.json só é substituído se tudo for válido.
 *  - Nenhuma flag de anti-detecção ou bot-evasion é usada.
 */

import http from "http";
import https from "https";
import fs from "fs";
import path from "path";
import { URL } from "url";
import { fileURLToPath } from "url";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

// ---------------------------------------------------------------------------
// Constantes
// ---------------------------------------------------------------------------

const CDP_HOST = "127.0.0.1";
const CDP_PORT = 9222;
const SUPABASE_PROJECT_REF = "mvdnidcyofoptzgkwurx";
const EXPECTED_SUPABASE_URL = `https://${SUPABASE_PROJECT_REF}.supabase.co`;
const FRONTEND_ORIGIN = "http://localhost:3000";
const BACKEND_ORGS_URL = "http://localhost:8080/api/v1/organizations";

const AUTH_DIR = path.resolve(__dirname, "../.auth");
const AUTH_FILE = path.join(AUTH_DIR, "owner.json");
const AUTH_FILE_TMP = path.join(AUTH_DIR, "owner.json.tmp");

// ---------------------------------------------------------------------------
// Helpers HTTP (Node built-ins apenas)
// ---------------------------------------------------------------------------

function httpGet(url: string): Promise<string> {
  return new Promise((resolve, reject) => {
    const parsed = new URL(url);
    const lib = parsed.protocol === "https:" ? https : http;
    const req = lib.get(url, (res) => {
      let body = "";
      res.on("data", (chunk: Buffer) => (body += chunk.toString()));
      res.on("end", () => {
        if (res.statusCode !== 200) {
          reject(new Error(`HTTP ${res.statusCode} ao acessar ${url}`));
        } else {
          resolve(body);
        }
      });
    });
    req.on("error", reject);
    req.setTimeout(10_000, () => {
      req.destroy(new Error(`Timeout ao acessar ${url}`));
    });
  });
}

function httpGetWithAuth(url: string, bearerToken: string): Promise<{ status: number; body: string }> {
  return new Promise((resolve, reject) => {
    const parsed = new URL(url);
    const lib = parsed.protocol === "https:" ? https : http;
    const options = {
      hostname: parsed.hostname,
      port: parsed.port || (parsed.protocol === "https:" ? 443 : 80),
      path: parsed.pathname + parsed.search,
      method: "GET",
      headers: {
        Authorization: `Bearer ${bearerToken}`,
        Accept: "application/json",
      },
    };
    const req = lib.request(options, (res) => {
      let body = "";
      res.on("data", (chunk: Buffer) => (body += chunk.toString()));
      res.on("end", () => resolve({ status: res.statusCode ?? 0, body }));
    });
    req.on("error", reject);
    req.setTimeout(10_000, () => {
      req.destroy(new Error(`Timeout ao acessar ${url}`));
    });
    req.end();
  });
}

// ---------------------------------------------------------------------------
// CDP client via WebSocket nativo do Node 22
// ---------------------------------------------------------------------------

type CdpSend = (method: string, params?: object) => Promise<unknown>;
interface CdpClient { send: CdpSend; close: () => void }

async function connectCDP(): Promise<CdpClient> {
  // 1. Obter lista de targets via REST CDP
  const targetsJson = await httpGet(`http://${CDP_HOST}:${CDP_PORT}/json`).catch(() => {
    throw new Error(
      `[CDP] Não foi possível conectar ao Chrome em ${CDP_HOST}:${CDP_PORT}.\n` +
      `Verifique se o Chrome foi iniciado com --remote-debugging-port=${CDP_PORT}.\n` +
      `Use: npm run test:e2e:open-chrome`
    );
  });

  const targets: Array<{ type: string; url: string; webSocketDebuggerUrl?: string }> = JSON.parse(targetsJson);

  // 2. Encontrar a aba no frontend local (localhost:3000)
  const frontendTarget = targets.find(
    (t) => t.type === "page" && (
      t.url.startsWith(FRONTEND_ORIGIN) ||
      t.url.startsWith("http://127.0.0.1:3000")
    )
  );

  if (!frontendTarget?.webSocketDebuggerUrl) {
    const availableUrls = targets
      .filter((t) => t.type === "page")
      .map((t) => `  - ${t.url}`)
      .join("\n");
    throw new Error(
      `[CDP] Nenhuma aba encontrada em ${FRONTEND_ORIGIN}.\n` +
      `Certifique-se de que fez login e está na página /panel antes de executar este script.\n` +
      `Abas abertas no momento:\n${availableUrls || "  (nenhuma)"}`
    );
  }

  const wsUrl = frontendTarget.webSocketDebuggerUrl;

  // 3. Conectar via WebSocket nativo do Node 22 (globalThis.WebSocket)
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(wsUrl);
    let msgId = 0;
    const pending = new Map<number, { resolve: (v: unknown) => void; reject: (e: Error) => void }>();

    const timeoutId = setTimeout(() => {
      ws.close();
      reject(new Error(`[CDP] Timeout ao conectar WebSocket em ${wsUrl}`));
    }, 10_000);

    ws.addEventListener("open", () => {
      clearTimeout(timeoutId);
      const send: CdpSend = (method: string, params: object = {}): Promise<unknown> => {
        return new Promise((res, rej) => {
          const id = ++msgId;
          pending.set(id, { resolve: res, reject: rej });
          ws.send(JSON.stringify({ id, method, params }));
          setTimeout(() => {
            if (pending.has(id)) {
              pending.delete(id);
              rej(new Error(`[CDP] Timeout no comando: ${method}`));
            }
          }, 15_000);
        });
      };
      const close = () => ws.close();
      resolve({ send, close });
    });

    ws.addEventListener("message", (event: MessageEvent) => {
      const msg = JSON.parse(event.data as string);
      if (msg.id && pending.has(msg.id)) {
        const handlers = pending.get(msg.id)!;
        pending.delete(msg.id);
        if (msg.error) {
          handlers.reject(new Error(`[CDP] Erro no comando: ${JSON.stringify(msg.error)}`));
        } else {
          handlers.resolve(msg.result);
        }
      }
    });

    ws.addEventListener("error", (event: Event) => {
      clearTimeout(timeoutId);
      reject(new Error(`[CDP] Erro WebSocket: ${(event as ErrorEvent).message ?? "desconhecido"}`));
    });

    ws.addEventListener("close", () => {
      pending.forEach(({ reject: rej }) => rej(new Error("[CDP] WebSocket fechado inesperadamente")));
      pending.clear();
    });
  });
}

// ---------------------------------------------------------------------------
// Extração de sessão Supabase via Runtime.evaluate
// ---------------------------------------------------------------------------

interface SupabaseSession {
  access_token: string;
  refresh_token: string;
  user: { id: string; email?: string };
}

async function extractSupabaseSession(cdp: CdpClient): Promise<SupabaseSession> {
  const result = await cdp.send("Runtime.evaluate", {
    expression: `
      (async () => {
        const projectRef = "${SUPABASE_PROJECT_REF}";
        const simpleKey = "sb-" + projectRef + "-auth-token";
        let sessionRaw = null;

        // Mapa de cookies
        const cookieMap = {};
        document.cookie.split(";").forEach(c => {
          const eqIdx = c.indexOf("=");
          if (eqIdx < 0) return;
          const k = c.slice(0, eqIdx).trim();
          const v = c.slice(eqIdx + 1).trim();
          cookieMap[k] = v;
        });

        // Tentativa 1: cookie simples
        if (cookieMap[simpleKey]) {
          try { sessionRaw = JSON.parse(decodeURIComponent(cookieMap[simpleKey])); } catch(e) {}
          if (!sessionRaw) {
            try { sessionRaw = JSON.parse(atob(cookieMap[simpleKey])); } catch(e) {}
          }
        }

        // Tentativa 2: cookies fragmentados .0, .1, ...
        if (!sessionRaw) {
          let chunks = [], i = 0;
          while (cookieMap[simpleKey + "." + i] !== undefined) {
            chunks.push(cookieMap[simpleKey + "." + i]);
            i++;
          }
          if (chunks.length > 0) {
            const combined = chunks.join("");
            try { sessionRaw = JSON.parse(decodeURIComponent(combined)); } catch(e) {}
            if (!sessionRaw) {
              try { sessionRaw = JSON.parse(atob(combined.replace(/-/g,"+").replace(/_/g,"/"))); } catch(e) {}
            }
          }
        }

        // Tentativa 3: localStorage
        if (!sessionRaw) {
          const lsValue = localStorage.getItem(simpleKey);
          if (lsValue) {
            try { sessionRaw = JSON.parse(lsValue); } catch(e) {}
          }
        }

        return sessionRaw;
      })()
    `,
    awaitPromise: true,
    returnByValue: true,
  }) as { result: { type: string; value?: unknown; description?: string } };

  const sessionValue = result?.result?.value;

  if (!sessionValue || typeof sessionValue !== "object") {
    throw new Error(
      `[AUTH] Não foi possível extrair a sessão Supabase da página.\n` +
      `Certifique-se de que:\n` +
      `  1. Você fez login com sucesso e está em http://localhost:3000/panel\n` +
      `  2. Os cookies sb-${SUPABASE_PROJECT_REF}-auth-token estão presentes\n` +
      `  3. O Next.js está rodando em localhost:3000\n` +
      `Resultado CDP: ${JSON.stringify(result?.result)}`
    );
  }

  const session = sessionValue as Record<string, unknown>;

  if (!session.access_token || typeof session.access_token !== "string") {
    throw new Error(`[AUTH] access_token ausente ou inválido. Chaves encontradas: ${JSON.stringify(Object.keys(session))}`);
  }
  if (!session.user || typeof session.user !== "object") {
    throw new Error(`[AUTH] Objeto user ausente na sessão.`);
  }

  return session as unknown as SupabaseSession;
}

// ---------------------------------------------------------------------------
// Validações de segurança
// ---------------------------------------------------------------------------

function validateSupabaseProject(accessToken: string): void {
  const parts = accessToken.split(".");
  if (parts.length !== 3) {
    throw new Error("[AUTH] Token de acesso não é um JWT válido (esperado 3 partes).");
  }

  let payload: Record<string, unknown>;
  try {
    const base64 = parts[1].replace(/-/g, "+").replace(/_/g, "/");
    const padded = base64 + "=".repeat((4 - (base64.length % 4)) % 4);
    payload = JSON.parse(Buffer.from(padded, "base64").toString("utf-8"));
  } catch {
    throw new Error("[AUTH] Falha ao decodificar payload JWT.");
  }

  const iss = payload.iss as string | undefined;
  if (!iss || !iss.includes(SUPABASE_PROJECT_REF)) {
    throw new Error(
      `[AUTH] Token não pertence ao projeto Supabase DEV esperado.\n` +
      `Esperado: issuer contendo '${SUPABASE_PROJECT_REF}'\n` +
      `Encontrado: '${iss}'\n` +
      `Use a conta do ambiente DEV (${EXPECTED_SUPABASE_URL}).`
    );
  }

  const exp = payload.exp as number | undefined;
  if (!exp || Date.now() / 1000 > exp) {
    throw new Error(
      `[AUTH] Token de acesso expirado (exp: ${exp ? new Date(exp * 1000).toISOString() : "ausente"}).`
    );
  }

  console.log(`[AUTH] ✓ Token pertence ao projeto '${SUPABASE_PROJECT_REF}' e está válido.`);
}

async function validateOwnerRole(accessToken: string): Promise<void> {
  console.log(`[AUTH] Validando papel OWNER via ${BACKEND_ORGS_URL} ...`);

  const { status, body } = await httpGetWithAuth(BACKEND_ORGS_URL, accessToken).catch((err: Error) => {
    throw new Error(
      `[AUTH] Falha ao chamar a API do backend para validar papel OWNER.\n` +
      `Certifique-se de que o backend Spring Boot está rodando em localhost:8080.\n` +
      `Detalhe: ${err.message}`
    );
  });

  if (status === 401 || status === 403) {
    throw new Error(`[AUTH] Token recusado pelo backend (HTTP ${status}). Token pode estar expirado.`);
  }
  if (status !== 200) {
    throw new Error(`[AUTH] Backend retornou status inesperado ${status} ao consultar organizações.`);
  }

  let orgs: Array<{ role?: string }>;
  try {
    orgs = JSON.parse(body);
  } catch {
    throw new Error(`[AUTH] Resposta do backend não é JSON válido: ${body.substring(0, 200)}`);
  }

  if (!Array.isArray(orgs)) {
    throw new Error(`[AUTH] Resposta do backend não é uma lista de organizações.`);
  }

  const hasOwner = orgs.some((org) => org.role === "OWNER");
  if (!hasOwner) {
    const roles = orgs.map((o) => o.role).join(", ") || "(nenhuma organização)";
    throw new Error(
      `[AUTH] O usuário autenticado não possui papel OWNER em nenhuma organização.\n` +
      `Papéis encontrados: ${roles}\n` +
      `Use uma conta Google que tenha criado pelo menos uma organização no ambiente DEV.`
    );
  }

  const ownerCount = orgs.filter((o) => o.role === "OWNER").length;
  console.log(`[AUTH] ✓ Usuário possui papel OWNER em ${ownerCount} organização(ões).`);
}

// ---------------------------------------------------------------------------
// Coleta e sanitização de storageState via CDP
// ---------------------------------------------------------------------------

interface CookieEntry {
  name: string;
  value: string;
  domain: string;
  path: string;
  expires?: number;
  httpOnly?: boolean;
  secure?: boolean;
  sameSite?: string;
}

interface StorageEntry { name: string; value: string }

interface OwnerJson {
  cookies: CookieEntry[];
  origins: Array<{ origin: string; localStorage: StorageEntry[] }>;
}

async function collectStorageState(cdp: CdpClient): Promise<OwnerJson> {
  // Coletar todos os cookies via Network.getAllCookies
  const cookiesResult = await cdp.send("Network.getAllCookies") as { cookies: CookieEntry[] };
  const allCookies: CookieEntry[] = cookiesResult.cookies || [];

  // SANITIZAÇÃO ESTRITA: apenas cookies de localhost / 127.0.0.1
  const allowedDomains = new Set(["localhost", "127.0.0.1"]);
  const sanitizedCookies = allCookies.filter((c) => {
    const domain = c.domain.startsWith(".") ? c.domain.slice(1) : c.domain;
    return allowedDomains.has(domain);
  });

  console.log(
    `[AUTH] Cookies totais: ${allCookies.length} → após sanitização (somente localhost): ${sanitizedCookies.length}`
  );

  // Verificar presença de cookies Supabase
  const supabaseCookies = sanitizedCookies.filter(
    (c) => c.name.startsWith(`sb-${SUPABASE_PROJECT_REF}-auth-token`)
  );
  if (supabaseCookies.length === 0) {
    throw new Error(
      `[AUTH] Nenhum cookie sb-${SUPABASE_PROJECT_REF}-auth-token encontrado em localhost.\n` +
      `Verifique se você está em http://localhost:3000/panel após o login.`
    );
  }
  console.log(`[AUTH] ✓ ${supabaseCookies.length} cookie(s) sb-${SUPABASE_PROJECT_REF}-auth-token encontrado(s).`);

  // Coletar localStorage apenas da origin localhost:3000
  const lsResult = await cdp.send("Runtime.evaluate", {
    expression: `
      (() => {
        const entries = [];
        for (let i = 0; i < localStorage.length; i++) {
          const key = localStorage.key(i);
          if (key) entries.push({ name: key, value: localStorage.getItem(key) || "" });
        }
        return entries;
      })()
    `,
    returnByValue: true,
  }) as { result: { value?: StorageEntry[] } };

  const localStorageEntries: StorageEntry[] = lsResult?.result?.value || [];
  console.log(`[AUTH] localStorage (localhost:3000): ${localStorageEntries.length} entrada(s).`);

  return {
    cookies: sanitizedCookies,
    origins: [{ origin: FRONTEND_ORIGIN, localStorage: localStorageEntries }],
  };
}

// ---------------------------------------------------------------------------
// Escrita atômica
// ---------------------------------------------------------------------------

function writeAtomically(filePath: string, tmpPath: string, data: unknown): void {
  if (!fs.existsSync(path.dirname(filePath))) {
    fs.mkdirSync(path.dirname(filePath), { recursive: true });
  }

  fs.writeFileSync(tmpPath, JSON.stringify(data, null, 2), "utf-8");

  // Verificação de integridade antes de substituir
  try {
    JSON.parse(fs.readFileSync(tmpPath, "utf-8"));
  } catch {
    fs.unlinkSync(tmpPath);
    throw new Error("[AUTH] Falha na verificação do arquivo temporário: JSON inválido.");
  }

  fs.renameSync(tmpPath, filePath);
  console.log(`[AUTH] ✓ ${filePath} gravado com sucesso (escrita atômica).`);
}

// ---------------------------------------------------------------------------
// Main
// ---------------------------------------------------------------------------

async function main(): Promise<void> {
  console.log("\n================================================================================");
  console.log("capture-auth.ts — Captura CDP de Sessão Supabase DEV");
  console.log("================================================================================\n");

  let cdp: CdpClient | null = null;

  try {
    // 1. Conectar ao Chrome via CDP
    console.log(`[CDP] Conectando ao Chrome em ${CDP_HOST}:${CDP_PORT} ...`);
    cdp = await connectCDP();
    console.log("[CDP] ✓ Conectado à aba localhost:3000");

    // 2. Habilitar domínio Network para acesso a cookies
    await cdp.send("Network.enable");

    // 3. Extrair sessão Supabase da página
    console.log("[AUTH] Extraindo sessão Supabase ...");
    const session = await extractSupabaseSession(cdp);
    console.log(`[AUTH] ✓ Sessão encontrada para: ${session.user.email || session.user.id}`);

    // 4. Validar projeto Supabase DEV via JWT issuer
    validateSupabaseProject(session.access_token);

    // 5. Validar papel OWNER via API real do backend
    await validateOwnerRole(session.access_token);

    // 6. Coletar e sanitizar storageState
    console.log("[AUTH] Coletando storageState (apenas localhost) ...");
    const storageState = await collectStorageState(cdp);

    // 7. Escrever owner.json atomicamente (somente se tudo válido)
    writeAtomically(AUTH_FILE, AUTH_FILE_TMP, storageState);

    console.log("\n================================================================================");
    console.log("✓ SUCESSO: owner.json gerado com segurança.");
    console.log(`  Localização: ${AUTH_FILE}`);
    console.log("  Próximo passo: execute npm run test:e2e:authenticated");
    console.log("================================================================================\n");

  } catch (err) {
    console.error("\n[ERRO]", err instanceof Error ? err.message : String(err));

    // Limpar arquivo temporário se ficou pendente (renameSync não executou)
    if (fs.existsSync(AUTH_FILE_TMP)) {
      try { fs.unlinkSync(AUTH_FILE_TMP); } catch { /* ignora */ }
    }

    // NÃO remover owner.json existente e válido — preserva sessão anterior para diagnóstico
    if (fs.existsSync(AUTH_FILE)) {
      console.error("[INFO] owner.json anterior foi preservado (não substituído por dados inválidos).");
    }

    process.exit(1);
  } finally {
    // Fechar conexão CDP em qualquer cenário
    if (cdp) {
      try { cdp.close(); } catch { /* ignora */ }
    }
  }
}

main();
