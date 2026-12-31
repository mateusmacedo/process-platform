import {
  fireEvent,
  type RenderResult,
  render,
  screen,
  within,
} from '@testing-library/react';
import { SessionProvider } from '@/core/session/session-context';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import type { AutomationApi } from '@/shared/api/automation-api';
import type { BindingApi } from '@/shared/api/binding-api';
import type { BoardApi } from '@/shared/api/board-api';
import type { CardApi } from '@/shared/api/card-api';
import {
  type FakeConnectionApi,
  fakeConnection,
  fakeConnectionApi,
} from '@/shared/api/connection-api-fake';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import type { ProcessApi } from '@/shared/api/process-api';
import type { RunApi } from '@/shared/api/run-api';
import type { TaskApi } from '@/shared/api/task-api';
import {
  TEST_WORKSPACE_ID,
  testSession,
} from '@/shared/process/process-providers-test-kit';
import { ToastProvider } from '@/shared/ui/toast';

import { ConnectionsScreen } from './connections-screen';

export const MANAGER_PERMISSIONS: readonly string[] = ['workspace:manage'];

export interface RenderConnectionsParams {
  /** O serviço simulado; sem ele, com uma conexão HTTP do espaço do teste. */
  readonly connections?: FakeConnectionApi;
  /** O workspace ativo; com `null`, sem nenhum. */
  readonly workspaceId?: string | null;
}

export interface ConnectionsView extends RenderResult {
  readonly connections: FakeConnectionApi;
}

/** A tela "Conexões" sobre o serviço `process` simulado e a sessão de quem administra o espaço. */
export function renderConnections(
  params: RenderConnectionsParams = {},
): ConnectionsView {
  const {
    connections = fakeConnectionApi([fakeConnection()]),
    workspaceId = TEST_WORKSPACE_ID,
  } = params;
  const api: PanelApi = {
    board: {} as BoardApi,
    cards: {} as CardApi,
    processes: {} as ProcessApi,
    bindings: {} as BindingApi,
    tasks: {} as TaskApi,
    runs: {} as RunApi,
    connections,
    automations: {} as AutomationApi,
    webhooks: {} as PanelApi['webhooks'],
    inboundIntegrations: {} as PanelApi['inboundIntegrations'],
    migrations: {} as PanelApi['migrations'],
    assistance: {} as PanelApi['assistance'],
    explanations: {} as PanelApi['explanations'],
  };
  const view = render(
    <SessionProvider value={testSession(workspaceId, MANAGER_PERMISSIONS)}>
      <PanelApiProvider value={api}>
        <ToastProvider>
          <SwitchGuardProvider>
            <ConnectionsScreen />
          </SwitchGuardProvider>
        </ToastProvider>
      </PanelApiProvider>
    </SessionProvider>,
  );
  return { ...view, connections };
}

/** Uma conexão HTTP com cabeçalhos e segredo configurado, para os testes de edição. */
export const CONNECTION_WITH_SECRET = fakeConnection({
  connectionId: 'c-1',
  name: 'API de pedidos',
  idempotencyHeader: 'Idempotency-Key',
  authHeader: 'Authorization',
  secretConfigured: true,
});

export function fillField(dialog: HTMLElement, label: string, value: string) {
  fireEvent.change(within(dialog).getByLabelText(label), {
    target: { value },
  });
}

export function fieldValue(dialog: HTMLElement, label: string): string {
  return (within(dialog).getByLabelText(label) as HTMLInputElement).value;
}

/** Abre a janela de uma conexão nova e devolve a janela. */
export async function openCreation() {
  fireEvent.click(await screen.findByRole('button', { name: 'Nova conexão' }));
  return screen.findByRole('dialog');
}

/** Abre a janela de edição da conexão de nome dado e devolve a janela. */
export async function openEdition(name: string) {
  fireEvent.click(
    await screen.findByRole('button', { name: `Editar a conexão ${name}` }),
  );
  return screen.findByRole('dialog');
}

export function clickIn(dialog: HTMLElement, label: string) {
  fireEvent.click(within(dialog).getByRole('button', { name: label }));
}
