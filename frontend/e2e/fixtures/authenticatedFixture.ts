import fs from "fs";
import path from "path";
import { test as baseTest, expect } from "./envGuard";

const AUTH_FILE_PATH = path.resolve(__dirname, "../../.auth/owner.json");

/**
 * Fixture para testes autenticados.
 * Exige obrigatoriamente a presença de .auth/owner.json com sessão válida do Supabase DEV.
 * Falha de forma clara e explícita caso o arquivo não exista ou esteja expirado (SEM USAR SKIP).
 */
export const test = baseTest.extend({
  storageState: async ({}, use) => {
    if (!fs.existsSync(AUTH_FILE_PATH)) {
      throw new Error(
        `\n===============================================================================\n` +
        `[PRÉ-REQUISITO PENDENTE] Sessão de teste não encontrada em: ${AUTH_FILE_PATH}\n` +
        `Os testes autenticados exigem uma sessão real do Supabase DEV.\n` +
        `Para obter a sessão, execute:\n` +
        `  npm run test:e2e:auth-setup\n` +
        `Faça login com a conta Google OWNER no navegador e aguarde o salvamento.\n` +
        `===============================================================================\n`
      );
    }
    await use(AUTH_FILE_PATH);
  },
  page: async ({ page }, use) => {
    // Validação de pré-voo: confirma se o token não expirou ao acessar rota protegida
    await page.goto("/panel");
    const currentUrl = page.url();
    if (currentUrl.includes("/login")) {
      throw new Error(
        `\n===============================================================================\n` +
        `[SESSÃO EXPIRADA] A sessão em .auth/owner.json foi recusada ou expirou.\n` +
        `Para renovar sua sessão, execute:\n` +
        `  npm run test:e2e:auth-setup\n` +
        `===============================================================================\n`
      );
    }
    await use(page);
  },
});

export { expect };
