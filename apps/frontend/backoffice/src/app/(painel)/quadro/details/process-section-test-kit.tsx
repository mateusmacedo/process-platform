import {
  act,
  fireEvent,
  type RenderResult,
  render,
  screen,
} from '@testing-library/react';
import type { ReactNode } from 'react';
import { SessionProvider } from '@/core/session/session-context';
import { createFakeAssistanceApi } from '@/shared/api/assistance-api-fake';
import type { AutomationApi } from '@/shared/api/automation-api';
import { fakeBindingApi } from '@/shared/api/binding-api-fake';
import type { BindingData } from '@/shared/api/binding-contract';
import type { BoardApi } from '@/shared/api/board-api';
import type { CardApi } from '@/shared/api/card-api';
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
import {
  type FakeTaskApi,
  fakeTask,
  fakeTaskApi,
} from '@/shared/api/task-api-fake';
import type { WebhookApi } from '@/shared/api/webhook-api';
import {
  TEST_WORKSPACE_ID,
  testSession,
} from '@/shared/process/process-providers-test-kit';

import type { BoardCommands } from '../board-commands';
import { CardProcessScopeProvider } from '../card-process-scope';

export const TEST_BOARD_ID = 'board-1';

/** Tudo que a seção de processo pode fazer, quando o teste não restringe. */
export const ALL_PROCESS_PERMISSIONS: readonly string[] = [
  'executions:read',
  'executions:start',
  'executions:manage',
  'tasks:complete',
  'boards:update',
];

/** Um vínculo do quadro que vale para qualquer tipo de cartão, com o que o teste não informar. */
export function testBinding(overrides: Partial<BindingData> = {}): BindingData {
  return {
    bindingKey: 'compras',
    version: 1,
    trigger: {
      kind: 'column',
      columnId: 'col-1',
      cardTypeMatch: 'any',
      cardTypeId: null,
    },
    processId: 'p-1',
    processVersion: 3,
    milestones: [],
    guardedColumnIds: [],
    manualColumnChangesDuringRun: 'allowed',
    onAutomatedMoveAtCapacity: 'exceed',
    activatedBy: 'person-1',
    activatedAt: '2026-12-10T12:00:00.000Z',
    ...overrides,
  };
}

export type ProcessCommandsFake = Pick<
  BoardCommands,
  'startRun' | 'delegateTask' | 'rereadCard'
>;

/**
 * Os comandos do quadro que a seção chama, simulados: o início é aceito, a delegação cria o filho `child-1` e a
 * releitura do card só é anotada.
 */
export function fakeProcessCommands(): ProcessCommandsFake {
  return {
    startRun: vi.fn(() => Promise.resolve(true)),
    delegateTask: vi.fn(() => Promise.resolve('child-1')),
    rereadCard: vi.fn(),
  };
}

export interface ProcessScreenParams {
  readonly runs?: FakeRunApi;
  /** Sem ele, o `task` com a tarefa da etapa do `fakeRun()`, sem responsável. */
  readonly tasks?: FakeTaskApi;
  /** Sem ele, o processo `p-1` ("Compras"), sem versão publicada. */
  readonly processes?: FakeProcessApi;
  readonly bindings?: readonly BindingData[];
  /** As rotas dos cartões que o teste usa, como a nova tentativa da espera por vaga; sem elas, nenhuma. */
  readonly cards?: Partial<CardApi>;
  /** As permissões da pessoa no workspace; por padrão, todas as da seção. */
  readonly permissions?: readonly string[];
  readonly children: ReactNode;
}

/** A tela montada, com os serviços simulados para o teste conferir o que a seção pediu. */
export interface ProcessScreen extends RenderResult {
  readonly runs: FakeRunApi;
  readonly tasks: FakeTaskApi;
}

/** Monta a seção de processo do card com a sessão, a API simulada e o escopo do quadro. */
export function renderProcessScreen(
  params: ProcessScreenParams,
): ProcessScreen {
  const {
    runs = fakeRunApi(),
    tasks = fakeTaskApi([fakeTask()]),
    processes = fakeProcessApi([{ id: 'p-1', name: 'Compras' }]),
    bindings = [],
    cards = {},
    permissions = ALL_PROCESS_PERMISSIONS,
    children,
  } = params;
  const api = {
    board: {} as BoardApi,
    cards: cards as CardApi,
    processes,
    bindings: fakeBindingApi(bindings),
    tasks,
    runs,
    connections: {} as ConnectionApi,
    automations: {} as AutomationApi,
    webhooks: {} as WebhookApi,
    inboundIntegrations: {} as InboundIntegrationApi,
    migrations: {} as MigrationApi,
    assistance: createFakeAssistanceApi(),
    explanations: {} as ExplanationApi,
  };
  const view = render(
    <SessionProvider value={testSession(TEST_WORKSPACE_ID, permissions)}>
      <PanelApiProvider value={api}>
        <CardProcessScopeProvider boardId={TEST_BOARD_ID}>
          {children}
        </CardProcessScopeProvider>
      </PanelApiProvider>
    </SessionProvider>,
  );
  return { ...view, runs, tasks };
}

/**
 * Espera "Decidir a etapa", que aparece quando a tarefa da etapa foi lida, pede a decisão e espera a janela ficar
 * pronta para o clique.
 *
 * WHY: a tarefa chega depois do `viewTask` assíncrono, e o `CModal` do CoreUI renderiza a janela no lugar antes de
 * levá-la ao `document.body`, recriando os botões; o `act` assíncrono espera as duas renderizações, e o botão buscado
 * depois dele não sai do documento antes do clique.
 */
export async function openDecision(): Promise<void> {
  const decide = await screen.findByRole('button', {
    name: 'Decidir a etapa',
  });
  await act(() => {
    fireEvent.click(decide);
    return Promise.resolve();
  });
}
