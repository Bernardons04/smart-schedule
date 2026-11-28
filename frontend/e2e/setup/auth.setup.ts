/**
 * auth.setup.ts
 *
 * Projeto "setup" do Playwright.
 * NÃO abre o Playwright Chromium para login — o usuário faz login manualmente
 * no Chrome real, que deve ser iniciado previamente com:
 *
 *   npm run test:e2e:open-chrome
 *
 * Este arquivo apenas valida que owner.json existe e é um JSON válido com
 * as propriedades esperadas (cookies + origins). Ele NÃO executa o script
 * CDP — esse script já foi executado separadamente via:
 *
 *   npm run test:e2e:capture-auth
 *
 * Separa responsabilidades:
 *  - Abertura do Chrome + login: npm run test:e2e:open-chrome (PowerShell)
 *  - Captura CDP + validação + gravação: npm run test:e2e:capture-auth
 *  - Verificação do artefato gerado: este arquivo (projeto "setup")
 */

import { test as setup, expect } from "@playwright/test";
import path from "path";
import fs from "fs";

const AUTH_DIR = path.resolve(__dirname, "../../.auth");
const AUTH_FILE = path.join(AUTH_DIR, "owner.json");

setup("verificar que owner.json está presente e bem-formado", async () => {
  // 1. Arquivo deve existir
  if (!fs.existsSync(AUTH_FILE)) {
    throw new Error(
      `\n================================================================================\n` +
      `[PRÉ-REQUISITO AUSENTE] ${AUTH_FILE} não encontrado.\n` +
      `\n` +
      `Para gerar a sessão autenticada, siga os passos:\n` +
      `\n` +
      `  1. Inicie o Chrome real com perfil isolado:\n` +
      `       npm run test:e2e:open-chrome\n` +
      `\n` +
      `  2. No Chrome aberto, acesse http://localhost:3000/login e faça login\n` +
      `     com sua conta Google OWNER. Aguarde ser redirecionado para /panel.\n` +
      `\n` +
      `  3. Sem fechar o Chrome, execute em outro terminal:\n` +
      `       npm run test:e2e:capture-auth\n` +
      `\n` +
      `  4. Após a confirmação de sucesso, execute:\n` +
      `       npm run test:e2e:authenticated\n` +
      `================================================================================\n`
    );
  }

  // 2. Deve ser JSON válido
  let parsed: unknown;
  try {
    parsed = JSON.parse(fs.readFileSync(AUTH_FILE, "utf-8"));
  } catch {
    throw new Error(
      `[SESSÃO INVÁLIDA] ${AUTH_FILE} existe mas não é um JSON válido.\n` +
      `Regenere com: npm run test:e2e:capture-auth`
    );
  }

  // 3. Deve ter estrutura mínima esperada pelo Playwright storageState
  const state = parsed as Record<string, unknown>;
  if (!Array.isArray(state.cookies)) {
    throw new Error(`[SESSÃO INVÁLIDA] owner.json não possui campo 'cookies' (array).`);
  }
  if (!Array.isArray(state.origins)) {
    throw new Error(`[SESSÃO INVÁLIDA] owner.json não possui campo 'origins' (array).`);
  }

  // 4. Verificar ausência de cookies de domínios externos (segurança)
  const externalCookies = (state.cookies as Array<{ domain?: string; name?: string }>).filter((c) => {
    const domain = (c.domain || "").startsWith(".") ? (c.domain || "").slice(1) : (c.domain || "");
    return domain !== "localhost" && domain !== "127.0.0.1";
  });

  if (externalCookies.length > 0) {
    const names = externalCookies.map((c) => `${c.name}@${c.domain}`).join(", ");
    throw new Error(
      `[SEGURANÇA] owner.json contém ${externalCookies.length} cookie(s) de domínio externo: ${names}.\n` +
      `Regenere com: npm run test:e2e:capture-auth`
    );
  }

  // 5. Verificar presença de pelo menos um cookie Supabase DEV
  const SUPABASE_REF = "mvdnidcyofoptzgkwurx";
  const supabaseCookies = (state.cookies as Array<{ name?: string }>).filter((c) =>
    (c.name || "").startsWith(`sb-${SUPABASE_REF}-auth-token`)
  );

  if (supabaseCookies.length === 0) {
    throw new Error(
      `[SESSÃO INVÁLIDA] owner.json não contém cookies de autenticação Supabase DEV (sb-${SUPABASE_REF}-auth-token*).\n` +
      `Regenere com: npm run test:e2e:capture-auth`
    );
  }

  console.log(
    `\n[SETUP] ✓ owner.json válido:\n` +
    `  - Cookies localhost: ${(state.cookies as unknown[]).length}\n` +
    `  - Cookies Supabase: ${supabaseCookies.length}\n` +
    `  - Origens: ${(state.origins as unknown[]).length}\n` +
    `  - Cookies externos: 0 (sanitizado)\n`
  );

  expect(fs.existsSync(AUTH_FILE)).toBeTruthy();
});
