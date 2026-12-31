import { type RenderResult, render } from '@testing-library/react';
import type { ReactNode } from 'react';
import { SessionProvider } from '@/core/session/session-context';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import type { AssistanceApi } from '@/shared/api/assistance-api';
import type { AutomationApi } from '@/shared/api/automation-api';
import type { BindingApi } from '@/shared/api/binding-api';
import type { BoardSummary, CardData } from '@/shared/api/board-contract';
import type { ConnectionApi } from '@/shared/api/connection-api';
import type { ExplanationApi } from '@/shared/api/explanation-api';
import type { InboundIntegrationApi } from '@/shared/api/inbound-integration-api';
import type { MigrationApi } from '@/shared/api/migration-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  type FakeProcessApi,
  fakeProcessApi,
} from '@/shared/api/process-api-fake';
import { type FakeRunApi, fakeRunApi } from '@/shared/api/run-api-fake';
import type { TaskApi } from '@/shared/api/task-api';
import type { WebhookApi } from '@/shared/api/webhook-api';
import {
  TEST_WORKSPACE_ID,
  testSession,
} from '@/shared/process/process-providers-test-kit';

import { fakeBoardReads } from '../board-reads-test-kit';

export interface RunScreenParams {
  readonly runs?: FakeRunApi;
  readonly processes?: FakeProcessApi;
  readonly boards?: readonly BoardSummary[];
  readonly cards?: readonly CardData[];
  readonly permissions?: readonly string[];
  readonly children: ReactNode;
}

/** A tela montada, com os serviços simulados para o teste conferir o que ela pediu. */
export interface RunScreen extends RenderResult {
  readonly runs: FakeRunApi;
}

/** Monta uma tela de execuções com a sessão do workspace do teste e a API simulada. */
export function renderRunScreen(params: RunScreenParams): RunScreen {
  const {
    runs = fakeRunApi(),
    processes = fakeProcessApi(),
    boards = [],
    cards = [],
    permissions = ['executions:read', 'executions:manage'],
    children,
  } = params;
  const reads = fakeBoardReads({ boards, cards });
  const api = {
    board: reads.board,
    cards: reads.cards,
    processes,
    bindings: {} as BindingApi,
    tasks: {} as TaskApi,
    runs,
    connections: {} as ConnectionApi,
    automations: {} as AutomationApi,
    webhooks: {} as WebhookApi,
    inboundIntegrations: {} as InboundIntegrationApi,
    migrations: {} as MigrationApi,
    assistance: {} as AssistanceApi,
    explanations: {} as ExplanationApi,
  };
  const view = render(
    <SwitchGuardProvider>
      <SessionProvider value={testSession(TEST_WORKSPACE_ID, permissions)}>
        <PanelApiProvider value={api}>{children}</PanelApiProvider>
      </SessionProvider>
    </SwitchGuardProvider>,
  );
  return { ...view, runs };
}
