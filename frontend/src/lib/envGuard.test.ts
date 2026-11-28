import { describe, it } from "node:test";
import assert from "node:assert/strict";
import { parseAndValidatePostgresJdbcUrl } from "../../e2e/fixtures/envGuard";

describe("parseAndValidatePostgresJdbcUrl", () => {
  it("deve aceitar URL local válida com porta padrão 5432 implícita", () => {
    const parsed = parseAndValidatePostgresJdbcUrl("jdbc:postgresql://localhost/smartschedule");
    assert.equal(parsed.host, "localhost");
    assert.equal(parsed.port, 5432);
    assert.equal(parsed.database, "smartschedule");
  });

  it("deve aceitar URL local válida com porta 5433 explícita e 127.0.0.1", () => {
    const parsed = parseAndValidatePostgresJdbcUrl("jdbc:postgresql://127.0.0.1:5433/smartschedule_test");
    assert.equal(parsed.host, "127.0.0.1");
    assert.equal(parsed.port, 5433);
    assert.equal(parsed.database, "smartschedule_test");
  });

  it("deve rejeitar URL com host remoto", () => {
    assert.throws(
      () => parseAndValidatePostgresJdbcUrl("jdbc:postgresql://db.prod.internal:5432/smartschedule"),
      /Host remoto não permitido na URL JDBC: db\.prod\.internal/
    );
  });

  it("deve rejeitar URL com porta não permitida (diferente de 5432 e 5433)", () => {
    assert.throws(
      () => parseAndValidatePostgresJdbcUrl("jdbc:postgresql://localhost:5434/smartschedule"),
      /Porta não permitida para PostgreSQL local: 5434/
    );
  });

  it("deve rejeitar URL malformada sem database", () => {
    assert.throws(
      () => parseAndValidatePostgresJdbcUrl("jdbc:postgresql://localhost"),
      /nome do banco de dados não informado/
    );
  });

  it("deve rejeitar URL com parâmetros de query adicionais", () => {
    assert.throws(
      () => parseAndValidatePostgresJdbcUrl("jdbc:postgresql://localhost:5432/smartschedule?sslmode=disable"),
      /Parâmetros de query ou fragmentos não são permitidos/
    );
  });

  it("deve rejeitar URL com credenciais embutidas", () => {
    assert.throws(
      () => parseAndValidatePostgresJdbcUrl("jdbc:postgresql://user:pass@localhost:5432/smartschedule"),
      /Credenciais embutidas na URL JDBC não são permitidas/
    );
  });

  it("deve rejeitar protocolo incorreto", () => {
    assert.throws(
      () => parseAndValidatePostgresJdbcUrl("jdbc:mysql://localhost:5432/smartschedule"),
      /Protocolo JDBC inválido/
    );
  });
});
