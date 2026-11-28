import { test, expect } from "../fixtures/envGuard";

test.describe("PWA Core, Manifest e Offline Fallback", () => {
  test("deve fornecer manifest válido e fallback offline quando a rede estiver indisponível", async ({
    page,
    context,
  }) => {
    // 1. Validar Web App Manifest
    const manifestResponse = await page.request.get("/manifest.webmanifest");
    expect(manifestResponse.status()).toBe(200);

    const manifest = await manifestResponse.json();
    expect(manifest.name).toContain("SmartSchedule");
    expect(manifest.short_name).toBe("SmartSchedule");
    expect(manifest.start_url).toBe("/");
    expect(manifest.display).toBe("standalone");
    expect(manifest.icons.length).toBeGreaterThanOrEqual(3);

    // 2. Registrar e aguardar controle ativo do Service Worker
    await page.goto("/");

    // Aguardar que o Service Worker esteja não apenas ready, mas controlando a página
    await page.evaluate(async () => {
      if ("serviceWorker" in navigator) {
        await navigator.serviceWorker.ready;
        if (!navigator.serviceWorker.controller) {
          await new Promise<void>((resolve) => {
            navigator.serviceWorker.addEventListener("controllerchange", () => resolve(), {
              once: true,
            });
            // Fallback caso já tenha mudado
            setTimeout(resolve, 1000);
          });
        }
      }
    });

    // Validar que navigator.serviceWorker.controller está ativo
    const hasController = await page.evaluate(() => {
      return "serviceWorker" in navigator && !!navigator.serviceWorker.controller;
    });
    expect(hasController).toBeTruthy();

    // 3. Simular offline
    await context.setOffline(true);

    try {
      // 4. Navegar offline para rota protegida/não em cache (deve cair em /offline)
      await page.goto("/panel");

      // Validar renderização do fallback offline
      await expect(page.locator("h1")).toContainText("Sem conexão com a internet");
      await expect(page.locator("text=Dicas para reconectar")).toBeVisible();
      await expect(page.locator("button:has-text('Tentar reconectar')")).toBeVisible();
    } finally {
      // Restaurar conectividade
      await context.setOffline(false);
    }
  });
});
