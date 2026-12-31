import { type RenderResult, render } from '@testing-library/react';
import { FakeAppConfigProvider } from '@/core/config/app-config-fake';
import { SessionProvider } from '@/core/session/session-context';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import type { AutomationApi } from '@/shared/api/automation-api';
import type { BindingApi } from '@/shared/api/binding-api';
import type { BoardApi } from '@/shared/api/board-api';
import type { CardApi } from '@/shared/api/card-api';
import type { ConnectionApi } from '@/shared/api/connection-api';
import {
  createFakeInboundApi,
  type FakeInboundApi,
} from '@/shared/api/inbound-integration-api-fake';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import type { ProcessApi } from '@/shared/api/process-api';
import type { RunApi } from '@/shared/api/run-api';
import type { TaskApi } from '@/shared/api/task-api';
import {
  createFakeWebhookApi,
  type FakeWebhookApi,
} from '@/shared/api/webhook-api-fake';
import type { WebhookData } from '@/shared/api/webhook-contract';
import {
  TEST_WORKSPACE_ID,
  testSession,
} from '@/shared/process/process-providers-test-kit';
import { ToastProvider } from '@/shared/ui/toast';
import { IntegrationsScreen } from './integrations-screen';

export const MANAGER_PERMISSIONS: readonly string[] = ['workspace:manage'];

/** Uma inscrição de teste; os campos que o teste não mexe ficam com valores estáveis. */
export function fakeWebhook(overrides: Partial<WebhookData> = {}): WebhookData {
  return {
    id: 'wh-1',
    name: 'Pedidos',
    url: 'https://pedidos.exemplo.com/eventos',
    events: ['card.created.v1'],
    enabled: true,
    removalPending: false,
    revision: 3,
    createdAt: '2026-12-10T10:00:00.000Z',
    updatedAt: '2026-12-10T10:00:00.000Z',
    ...overrides,
  };
}

export interface RenderIntegrationsParams {
  /** O serviço `integration` simulado; sem ele, com uma inscrição do espaço do teste. */
  readonly webhooks?: FakeWebhookApi;
  /** As integrações de entrada simuladas; sem elas, a aba começa vazia. */
  readonly inbound?: FakeInboundApi;
  /** Os quadros e colunas que o seletor e a lista leem; sem eles, a aba de entradas não lê quadro nenhum. */
  readonly board?: BoardApi;
  /** O workspace ativo; com `null`, nenhum. */
  readonly workspaceId?: string | null;
  /** A origem pública do serviço de integrações; sem ela, a tela mostra o caminho relativo. */
  readonly integrationEventsOrigin?: string | null;
}

export interface IntegrationsView extends RenderResult {
  readonly webhooks: FakeWebhookApi;
  readonly inbound: FakeInboundApi;
}

/** A tela "Integrações" sobre o serviço `integration` simulado e a sessão de quem administra o espaço. */
export function renderIntegrations(
  params: RenderIntegrationsParams = {},
): IntegrationsView {
  const {
    webhooks = createFakeWebhookApi([fakeWebhook()]),
    inbound = createFakeInboundApi(),
    board = {} as BoardApi,
    workspaceId = TEST_WORKSPACE_ID,
    integrationEventsOrigin = null,
  } = params;
  const api: PanelApi = {
    board,
    cards: {} as CardApi,
    processes: {} as ProcessApi,
    bindings: {} as BindingApi,
    tasks: {} as TaskApi,
    runs: {} as RunApi,
    connections: {} as ConnectionApi,
    automations: {} as AutomationApi,
    webhooks,
    inboundIntegrations: inbound,
    migrations: {} as PanelApi['migrations'],
    assistance: {} as PanelApi['assistance'],
    explanations: {} as PanelApi['explanations'],
  };
  const view = render(
    <FakeAppConfigProvider config={{ integrationEventsOrigin }}>
      <SessionProvider value={testSession(workspaceId, MANAGER_PERMISSIONS)}>
        <PanelApiProvider value={api}>
          <ToastProvider>
            <SwitchGuardProvider>
              <IntegrationsScreen />
            </SwitchGuardProvider>
          </ToastProvider>
        </PanelApiProvider>
      </SessionProvider>
    </FakeAppConfigProvider>,
  );
  return { ...view, webhooks, inbound };
}
