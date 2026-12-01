import type { Page, Route } from '@playwright/test';

import { isPanelApiCall } from './panel-api-relay';

const SCENARIO_HEADER = 'x-mock-scenario';

/** `slow` atrasa só as respostas de sucesso; `error` responde 500 e `unavailable`, 503. */
export type MockScenario = 'slow' | 'error' | 'unavailable';

export interface ScenarioSwitch {
  /** Liga o cenário nas próximas chamadas da página à API, no lugar do que estiver ligado. */
  readonly start: (scenario: MockScenario) => Promise<void>;
  /** Volta as chamadas da página à API ao normal. */
  readonly stop: () => Promise<void>;
}

type RouteHandler = (route: Route) => Promise<void>;

/**
 * WHY: o cabeçalho entra só nas chamadas à API do painel (`/panel-api/*`); mandá-lo em todas as requisições da página
 * o levaria também ao servidor do painel, que não é o mock. O `fallback` entrega a chamada, já com o cabeçalho, ao
 * repasse do BFF simulado (`panel-api-relay.ts`), que a leva ao mock.
 */
export function createScenarioSwitch(page: Page): ScenarioSwitch {
  let active: RouteHandler | null = null;

  async function stop(): Promise<void> {
    if (active === null) {
      return;
    }
    await page.unroute(isPanelApiCall, active);
    active = null;
  }

  async function start(scenario: MockScenario): Promise<void> {
    await stop();
    const handler: RouteHandler = (route) =>
      route.fallback({
        headers: { ...route.request().headers(), [SCENARIO_HEADER]: scenario },
      });
    await page.route(isPanelApiCall, handler);
    active = handler;
  }

  return { start, stop };
}
