import { test, expect } from "../fixtures/authenticatedFixture";

test.describe("Dashboard de Métricas e KPIs Reais", () => {
  test("deve renderizar os 4 cards de KPI reais e alternar períodos 7d, 30d e month", async ({
    page,
  }) => {
    await page.goto("/panel");

    // 1. Validar presença dos 4 KPI Cards reais de MetricsKpiCards.tsx
    await expect(page.locator("text=Receita Realizada")).toBeVisible();
    await expect(page.locator("text=Ticket Médio")).toBeVisible();
    await expect(page.locator("text=Taxa de No-Show")).toBeVisible();
    await expect(page.locator("text=Pendentes")).toBeVisible();

    // 2. Testar alternância entre os períodos reais
    const btn7d = page.locator("button:has-text('Últimos 7 dias')");
    const btn30d = page.locator("button:has-text('Últimos 30 dias')");
    const btnMonth = page.locator("button:has-text('Mês atual')");

    await expect(btn7d).toBeVisible();
    await expect(btn30d).toBeVisible();
    await expect(btnMonth).toBeVisible();

    // Clicar em 7 dias e aguardar resposta
    await btn7d.click();
    await expect(page.locator("text=Receita Realizada")).toBeVisible();

    // Clicar em Mês atual e aguardar resposta
    await btnMonth.click();
    await expect(page.locator("text=Receita Realizada")).toBeVisible();

    // Retornar para 30 dias
    await btn30d.click();
    await expect(page.locator("text=Receita Realizada")).toBeVisible();
  });
});
