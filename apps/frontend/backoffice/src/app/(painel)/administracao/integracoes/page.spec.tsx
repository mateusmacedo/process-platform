import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { SessionProvider } from '@/core/session/session-context';
import type { AutomationApi } from '@/shared/api/automation-api';
import type { BindingApi } from '@/shared/api/binding-api';
import type { BoardApi } from '@/shared/api/board-api';
import type { CardApi } from '@/shared/api/card-api';
import type { ConnectionApi } from '@/shared/api/connection-api';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import type { ProcessApi } from '@/shared/api/process-api';
import type { RunApi } from '@/shared/api/run-api';
import type { TaskApi } from '@/shared/api/task-api';
import { createFakeWebhookApi } from '@/shared/api/webhook-api-fake';
import {
  TEST_WORKSPACE_ID,
  testSession,
} from '@/shared/process/process-providers-test-kit';
import { ToastProvider } from '@/shared/ui/toast';
import { fakeWebhook, MANAGER_PERMISSIONS } from './integrations-test-kit';
import IntegrationsPage from './page';

describe('página Integrações', () => {
  it('monta o título, o subtítulo e a lista de webhooks do espaço', async () => {
    const webhooks = createFakeWebhookApi([fakeWebhook()]);
    const api: PanelApi = {
      board: {} as BoardApi,
      cards: {} as CardApi,
      processes: {} as ProcessApi,
      bindings: {} as BindingApi,
      tasks: {} as TaskApi,
      runs: {} as RunApi,
      connections: {} as ConnectionApi,
      automations: {} as AutomationApi,
      webhooks,
      inboundIntegrations: {} as PanelApi['inboundIntegrations'],
      migrations: {} as PanelApi['migrations'],
      assistance: {} as PanelApi['assistance'],
      explanations: {} as PanelApi['explanations'],
    };
    render(
      <SessionProvider
        value={testSession(TEST_WORKSPACE_ID, MANAGER_PERMISSIONS)}
      >
        <PanelApiProvider value={api}>
          <ToastProvider>
            <IntegrationsPage />
          </ToastProvider>
        </PanelApiProvider>
      </SessionProvider>,
    );

    expect(
      screen.getByRole('heading', { level: 1, name: 'Integrações' }),
    ).toBeTruthy();
    expect(
      screen.getByRole('heading', { level: 2, name: 'Webhooks' }),
    ).toBeTruthy();
    expect(await screen.findByText('Pedidos')).toBeTruthy();
  });
});
