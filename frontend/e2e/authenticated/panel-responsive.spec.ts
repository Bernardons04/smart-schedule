import { test, expect } from "../fixtures/authenticatedFixture";

test.describe("Responsividade do Painel, Sidebar, Drawer e FullCalendar", () => {
  test("deve exibir sidebar fixa no desktop e alternar para drawer mobile com visualização diária no calendário", async ({
    page,
    isMobile,
  }) => {
    await page.goto("/panel");

    // Aguarda carregar o painel da organização
    await expect(page.locator("h1")).toBeVisible();

    if (isMobile) {
      // 1. Cenário Mobile (390x844)
      // A sidebar desktop deve estar oculta
      const desktopSidebar = page.locator("aside.hidden.md\\:flex");
      await expect(desktopSidebar).toBeHidden();

      // O botão hambúrguer deve estar visível no Header
      const hamburgerButton = page.locator("button[aria-label='Abrir menu de navegação']");
      await expect(hamburgerButton).toBeVisible();

      // Abrir o Drawer
      await hamburgerButton.click();

      // Validar diálogo e backdrop
      const drawer = page.locator("div[role='dialog'][aria-label='Menu de navegação']");
      await expect(drawer).toBeVisible();

      // Fechar via botão fechar no Drawer
      const closeButton = drawer.locator("button[aria-label='Fechar menu']");
      await expect(closeButton).toBeVisible();
      await closeButton.click();
      await expect(drawer).toBeHidden();

      // Navegar para agendamentos e validar calendário em timeGridDay
      await page.goto(`${page.url().replace(/\/$/, "")}/bookings`);
      await expect(page.locator(".fc")).toBeVisible();
      // Em mobile, a view deve ser diária (timeGridDay)
      await expect(page.locator(".fc-timeGridDay-view")).toBeVisible();
    } else {
      // 2. Cenário Desktop (1280x800)
      // A sidebar desktop deve estar visível
      const desktopSidebar = page.locator("aside");
      await expect(desktopSidebar.first()).toBeVisible();

      // O botão hambúrguer deve estar oculto
      const hamburgerButton = page.locator("button[aria-label='Abrir menu de navegação']");
      await expect(hamburgerButton).toBeHidden();

      // Navegar para agendamentos e validar calendário em timeGridWeek
      await page.goto(`${page.url().replace(/\/$/, "")}/bookings`);
      await expect(page.locator(".fc")).toBeVisible();
      // Em desktop, a view deve ser semanal (timeGridWeek)
      await expect(page.locator(".fc-timeGridWeek-view")).toBeVisible();
    }
  });
});
