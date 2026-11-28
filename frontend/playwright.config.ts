import { defineConfig, devices } from "@playwright/test";

// Configuração do banco local 5433 estritamente auditada
const dbHost = "localhost";
const dbPort = "5433";
const dbName = "smartschedule";
const dbUrl = `jdbc:postgresql://${dbHost}:${dbPort}/${dbName}`;

// 1. Runtime DML (smartschedule_app)
const dbAppUsername = process.env.SPRING_DATASOURCE_USERNAME || process.env.DATABASE_USERNAME || "smartschedule_app";
const dbAppPassword = process.env.SPRING_DATASOURCE_PASSWORD || process.env.DATABASE_PASSWORD;

// 2. Flyway DDL (postgres)
const flywayUser = process.env.FLYWAY_USER || "postgres";
const flywayPassword = process.env.FLYWAY_PASSWORD;

// Validação fail-closed das senhas do banco: sem fallbacks hardcoded em arquivos versionados
if (!dbAppPassword) {
  throw new Error(
    `[SECURITY GUARD] Senha do usuário de aplicação (${dbAppUsername}) ausente. ` +
    `Configure a variável de ambiente DATABASE_PASSWORD ou SPRING_DATASOURCE_PASSWORD antes de executar os testes E2E.`
  );
}

if (!flywayPassword) {
  throw new Error(
    `[SECURITY GUARD] Senha do usuário de migrações DDL (${flywayUser}) ausente. ` +
    `Configure a variável de ambiente FLYWAY_PASSWORD antes de executar os testes E2E.`
  );
}

export default defineConfig({
  testDir: "./e2e",
  fullyParallel: false,
  forbidOnly: !!process.env.CI,
  retries: 0,
  workers: 1,
  reporter: [["list"], ["html", { open: "never" }]],

  use: {
    baseURL: "http://localhost:3000",
    trace: "on-first-retry",
    screenshot: "only-on-failure",
  },

  webServer: [
    // 1. Backend Spring Boot (sobe primeiro e bloqueia até o banco responder)
    {
      command: `.\\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--spring.datasource.url=${dbUrl}"`,
      cwd: "../backend",
      url: "http://localhost:8080/api/v1/public/organizations/demo-barbearia-vintage",
      reuseExistingServer: false,
      timeout: 120_000,
      env: {
        ...process.env,
        DATABASE_URL: dbUrl,
        SPRING_DATASOURCE_URL: dbUrl,
        SPRING_DATASOURCE_USERNAME: dbAppUsername,
        SPRING_DATASOURCE_PASSWORD: dbAppPassword,
        FLYWAY_USER: flywayUser,
        FLYWAY_PASSWORD: flywayPassword,
      },
    },
    // 2. Frontend Next.js (só inicia após o backend estar pronto)
    {
      command: "npm run start",
      url: "http://localhost:3000",
      reuseExistingServer: false,
      timeout: 60_000,
      env: {
        ...process.env,
        PORT: "3000",
        NEXT_PUBLIC_API_URL: "http://localhost:8080",
        NEXT_PUBLIC_SUPABASE_URL: "https://mvdnidcyofoptzgkwurx.supabase.co",
      },
    },
  ],

  projects: [
    {
      name: "setup",
      testDir: "./e2e/setup",
      testMatch: "auth.setup.ts",
      use: {
        ...devices["Desktop Chrome"],
        headless: false,
      },
    },
    {
      name: "desktop",
      testIgnore: ["**/setup/**"],
      use: {
        ...devices["Desktop Chrome"],
        viewport: { width: 1280, height: 800 },
      },
    },
    {
      name: "mobile",
      testIgnore: ["**/setup/**"],
      use: {
        ...devices["Pixel 5"],
        viewport: { width: 390, height: 844 },
      },
    },
  ],
});
