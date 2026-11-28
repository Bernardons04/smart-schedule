import { test, expect } from "../fixtures/authenticatedFixture";

test.describe("Isolamento de Organização / Proteção contra Acesso Indevido", () => {
  test("deve retornar 404 ao tentar acessar ID de organização inexistente ou não autorizada", async ({
    page,
  }) => {
    // Tentar acessar UUID inexistente
    const response = await page.goto("/panel/00000000-0000-0000-0000-000000000000");

    // O Next.js invoca notFound(), gerando status 404
    expect(response?.status()).toBe(404);
    await expect(page.locator("body")).toContainText("404");
  });
});
