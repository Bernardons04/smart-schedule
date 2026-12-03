import { test, expect } from "../fixtures/envGuard";

test.describe("Fluxo de Agendamento Público e Barreira de Autenticação", () => {
  test("deve navegar no catálogo da empresa demo e preparar agendamento até a barreira de login", async ({
    page,
  }) => {
    // 1. Acessar a página pública da empresa demo
    await page.goto("/schedule/demo-barbearia-vintage");

    // Validar carregamento do nome do estabelecimento
    await expect(page.locator("h1")).toContainText("Barbearia Vintage");

    // 2. Passo 1: Selecionar o primeiro serviço visível
    const serviceButtons = page.locator("section:has-text('Escolha um Serviço') button");
    await expect(serviceButtons.first()).toBeVisible();
    await serviceButtons.first().click();

    // 3. Passo 2: Selecionar o primeiro profissional disponível para o serviço
    const profButtons = page.locator("section:has-text('Escolha o Profissional') button");
    await expect(profButtons.first()).toBeVisible();
    await profButtons.first().click();

    // 4. Passo 3: Descoberta dinâmica de disponibilidade
    await expect(page.locator("section:has-text('Data e Horário')")).toBeVisible();
    const dateInput = page.locator("input[type='date']");

    // Buscar data futura com horário vago (iterando até 7 dias)
    let foundSlot = false;
    const baseDate = new Date();

    for (let dayOffset = 1; dayOffset <= 7; dayOffset++) {
      const targetDate = new Date(baseDate);
      targetDate.setDate(targetDate.getDate() + dayOffset);
      const isoDate = targetDate.toISOString().split("T")[0];

      await dateInput.fill(isoDate);
      await dateInput.dispatchEvent("change");

      // Aguarda resposta de slots da API
      const slotsContainer = page.locator("section:has-text('Data e Horário')");
      // Espera texto de busca sumir
      await expect(slotsContainer.locator("text=Buscando horários disponíveis...")).toHaveCount(0, {
        timeout: 5000,
      });

      // Checa se há botões de slots disponíveis
      const slotButtons = slotsContainer.locator("div.grid button");
      await page.waitForTimeout(300);
      const count = await slotButtons.count();

      if (count > 0) {
        // Clica no primeiro horário disponível
        await slotButtons.first().click();
        foundSlot = true;
        break;
      }
    }

    expect(foundSlot).toBeTruthy();

    // 5. Passo 4: Confirmação e Barreira de Autenticação
    const confirmationSection = page.locator("section:has-text('Confirmação do Agendamento')");
    await expect(confirmationSection).toBeVisible();

    const loginButton = confirmationSection.locator("button:has-text('Entrar com Google e Agendar')");
    await expect(loginButton).toBeVisible();

    // Neutralizar o redirecionamento OAuth do Supabase mantendo a execução na página para validar sessionStorage
    await page.evaluate(() => {
      // Intercepta window.location.assign ou replace
      (window as any).__capturedStorage = null;
      const orig = window.sessionStorage.setItem;
      window.sessionStorage.setItem = function (k, v) {
        if (k.startsWith("smartschedule_pending_")) {
          (window as any).__capturedStorage = v;
        }
        orig.apply(this, [k, v]);
      };
      
      // Monkey patch para supabase auth no cliente
      const proto = Object.getPrototypeOf(window);
      if (proto) {
        // impede unload
        window.addEventListener("beforeunload", (e) => {
          e.stopImmediatePropagation();
        }, true);
      }
    });

    // Clicar e extrair o valor de sessionStorage imediatamente durante o evento
    const pendingStorage = await page.evaluate(async () => {
      const origSetItem = window.sessionStorage.setItem;
      let captured: string | null = null;
      window.sessionStorage.setItem = function(k, v) {
        if (k.startsWith("smartschedule_pending_")) {
          captured = v;
        }
        origSetItem.apply(this, [k, v]);
      };

      // Dispara o handler React do botão
      const button = Array.from(document.querySelectorAll("button")).find(b => b.textContent?.includes("Entrar com Google e Agendar"));
      if (button) {
        button.click();
      }
      return captured || window.sessionStorage.getItem("smartschedule_pending_demo-barbearia-vintage");
    });

    expect(pendingStorage).not.toBeNull();
    const parsed = JSON.parse(pendingStorage!);
    expect(parsed.slug).toBe("demo-barbearia-vintage");
    expect(parsed.serviceId).toBeDefined();
    expect(parsed.professionalId).toBeDefined();
    expect(parsed.startTime).toBeDefined();
  });
});
