import { test as baseTest, expect } from "@playwright/test";

export interface ParsedJdbcUrl {
  protocol: string;
  subprotocol: string;
  host: string;
  port: number;
  database: string;
  hasQueryParams: boolean;
}

/**
 * Parsing rigoroso e determinístico de URL JDBC do PostgreSQL.
 * Valida formato estrito: jdbc:postgresql://<host>[:<port>]/<database>
 * Rejeita parâmetros adicionais, credenciais embutidas ou estruturas anômalas.
 */
export function parseAndValidatePostgresJdbcUrl(urlStr: string): ParsedJdbcUrl {
  if (!urlStr || typeof urlStr !== "string") {
    throw new Error("[SECURITY GUARD] URL de banco vazia ou inválida.");
  }

  const trimmed = urlStr.trim();

  // 1. Validar prefixo obrigatório
  const expectedPrefix = "jdbc:postgresql://";
  if (!trimmed.startsWith(expectedPrefix)) {
    throw new Error("[SECURITY GUARD] Protocolo JDBC inválido. Esperado 'jdbc:postgresql://'.");
  }

  const remainder = trimmed.slice(expectedPrefix.length);

  // 2. Rejeitar parâmetros de query (?) ou fragmentos (#) para evitar manipulação de conexão
  if (remainder.includes("?") || remainder.includes("#")) {
    throw new Error("[SECURITY GUARD] Parâmetros de query ou fragmentos não são permitidos na URL JDBC de teste.");
  }

  // 3. Rejeitar credenciais embutidas na URL (user:pass@)
  if (remainder.includes("@")) {
    throw new Error("[SECURITY GUARD] Credenciais embutidas na URL JDBC não são permitidas.");
  }

  // 4. Separar host:port e database
  const slashIndex = remainder.indexOf("/");
  if (slashIndex === -1) {
    throw new Error("[SECURITY GUARD] URL JDBC malformada: nome do banco de dados não informado.");
  }

  const hostPortPart = remainder.slice(0, slashIndex);
  const database = remainder.slice(slashIndex + 1);

  if (!database || !/^[a-zA-Z0-9_-]+$/.test(database)) {
    throw new Error("[SECURITY GUARD] Nome de banco de dados inválido na URL JDBC.");
  }

  // 5. Validar Host e Porta
  let host = hostPortPart;
  let port = 5432; // Default padrão PostgreSQL

  if (hostPortPart.includes(":")) {
    const parts = hostPortPart.split(":");
    if (parts.length !== 2) {
      throw new Error("[SECURITY GUARD] Estrutura de host e porta malformada na URL JDBC.");
    }
    host = parts[0];
    const parsedPort = Number(parts[1]);
    if (isNaN(parsedPort) || parsedPort <= 0 || parsedPort > 65535 || String(parsedPort) !== parts[1]) {
      throw new Error("[SECURITY GUARD] Porta inválida na URL JDBC.");
    }
    port = parsedPort;
  }

  if (!host || (host !== "localhost" && host !== "127.0.0.1")) {
    throw new Error(`[SECURITY GUARD] Host remoto não permitido na URL JDBC: ${host}`);
  }

  if (port !== 5432 && port !== 5433) {
    throw new Error(`[SECURITY GUARD] Porta não permitida para PostgreSQL local: ${port}. Permitidas: 5432 ou 5433.`);
  }

  return {
    protocol: "jdbc",
    subprotocol: "postgresql",
    host,
    port,
    database,
    hasQueryParams: false,
  };
}

/**
 * Validação rigorosa fail-closed do ambiente de execução.
 * Impede que testes rodem acidentalmente contra produção, staging ou banco remoto.
 */
export async function assertLocalEnvironmentGuard() {
  // 1. Validar URL do Supabase DEV
  const supabaseUrl = process.env.NEXT_PUBLIC_SUPABASE_URL || "https://mvdnidcyofoptzgkwurx.supabase.co";
  const EXPECTED_SUPABASE_DEV = "https://mvdnidcyofoptzgkwurx.supabase.co";
  if (supabaseUrl !== EXPECTED_SUPABASE_DEV) {
    throw new Error(
      `[SECURITY GUARD] NEXT_PUBLIC_SUPABASE_URL diverge do projeto DEV esperado. Execução abortada para proteção.`
    );
  }

  // 2. Validar NEXT_PUBLIC_API_URL
  const apiUrl = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080";
  try {
    const parsedApiUrl = new URL(apiUrl);
    if (parsedApiUrl.hostname !== "localhost" && parsedApiUrl.hostname !== "127.0.0.1") {
      throw new Error(`Hostname não local: ${parsedApiUrl.hostname}`);
    }
  } catch (err: unknown) {
    throw new Error(
      `[SECURITY GUARD] NEXT_PUBLIC_API_URL (${apiUrl}) não aponta para host local (localhost ou 127.0.0.1). Execução abortada.`
    );
  }

  // 3. Validar variáveis que definem ou sobrescrevem a URL JDBC
  const springUrl = process.env.SPRING_DATASOURCE_URL;
  const dbUrl = process.env.DATABASE_URL;

  // Se ambas estiverem definidas, garantir consistência ou ausência de conflito de host/porta
  if (springUrl && dbUrl) {
    const parsedSpring = parseAndValidatePostgresJdbcUrl(springUrl);
    const parsedDb = parseAndValidatePostgresJdbcUrl(dbUrl);
    if (parsedSpring.host !== parsedDb.host || parsedSpring.port !== parsedDb.port) {
      throw new Error(
        `[SECURITY GUARD] Conflito entre SPRING_DATASOURCE_URL e DATABASE_URL (hosts ou portas divergentes).`
      );
    }
  } else if (springUrl) {
    parseAndValidatePostgresJdbcUrl(springUrl);
  } else if (dbUrl) {
    parseAndValidatePostgresJdbcUrl(dbUrl);
  }

  // 4. Conectividade real com PostgreSQL via consulta ao backend
  try {
    const res = await fetch("http://localhost:8080/api/v1/public/organizations/demo-barbearia-vintage", {
      headers: { Accept: "application/json" },
    });
    if (!res.ok) {
      throw new Error(`HTTP status ${res.status}`);
    }
    const data = await res.json();
    if (data.slug !== "demo-barbearia-vintage") {
      throw new Error("Resposta da organização demo inesperada");
    }
  } catch (err: unknown) {
    throw new Error(
      `[SECURITY GUARD] Falha ao verificar conectividade do backend com o PostgreSQL local em http://localhost:8080. ` +
      `Verifique se o backend Spring Boot está em execução no profile local e com o banco de dados ativo. Detalhe: ${err instanceof Error ? err.message : String(err)}`
    );
  }
}

export const test = baseTest.extend({
  page: async ({ page, baseURL }, use) => {
    // 5. Validar baseURL local
    if (!baseURL || (!baseURL.includes("localhost") && !baseURL.includes("127.0.0.1"))) {
      throw new Error(
        `[SECURITY GUARD] baseURL inválida: ${baseURL}. Apenas localhost ou 127.0.0.1 são permitidos.`
      );
    }

    await assertLocalEnvironmentGuard();
    await use(page);
  },
});

export { expect };
