import { render, screen, within } from '@testing-library/react';
import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import { failed, succeeded } from '@/shared/api/api-result';
import { createFakeAssistanceApi } from '@/shared/api/assistance-api-fake';
import type { AutomationApi } from '@/shared/api/automation-api';
import type { BindingApi } from '@/shared/api/binding-api';
import type { BoardApi } from '@/shared/api/board-api';
import type { BoardSummary, CardData } from '@/shared/api/board-contract';
import type { CardApi } from '@/shared/api/card-api';
import type { ConnectionApi } from '@/shared/api/connection-api';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import type { RunApi } from '@/shared/api/run-api';
import {
  type FakeTaskApi,
  fakeTask,
  fakeTaskApi,
} from '@/shared/api/task-api-fake';
import type { DirectoryDetails } from '@/shared/process/workspace-directory';

import { TaskInbox } from './task-inbox';

export const WORKSPACE_ID = 'w-1';
/** A pessoa logada nos testes da caixa, com o papel "Diretoria" no espaço. */
export const ME = 'person-1';

const SALES = { id: 'board-1', name: 'Vendas' } as BoardSummary;
const SUPPORT = { id: 'board-2', name: 'Suporte' } as BoardSummary;

/** Os papéis, os agrupamentos e os membros do espaço, como o `access` os devolve; o espaço não tem cargo. */
export const DIRECTORY: DirectoryDetails = {
  roles: [
    { id: 'r-dir', name: 'Diretoria' },
    { id: 'r-fin', name: 'Financeiro' },
  ],
  groups: [
    { kind: 'group', id: 'g-tax', name: 'Fiscal' },
    { kind: 'unit', id: 'g-south', name: 'Filial Sul' },
  ],
  members: [
    { personId: ME, name: 'Ana', email: 'ana@exemplo.com', roles: ['r-dir'] },
    { personId: 'person-2', name: 'Bruno', email: '', roles: ['r-fin'] },
  ],
};

function cardOf(id: string, code: string, title: string): CardData {
  return { id, boardId: 'board-1', code, title } as CardData;
}

const CARDS = new Map([
  ['c-1', cardOf('c-1', 'VD-1', 'Contrato Alfa')],
  ['c-2', cardOf('c-2', 'VD-2', 'Compra de notebooks')],
]);

function boardApi(): BoardApi {
  const listBoards: BoardApi['listBoards'] = async () =>
    succeeded({ items: [SALES, SUPPORT], nextCursor: null });
  return { listBoards } as BoardApi;
}

function cardApi(): CardApi {
  const viewCard: CardApi['viewCard'] = async ({ cardId }) => {
    const card = CARDS.get(cardId);
    return card ? succeeded(card) : failed({ kind: 'not-found', status: 404 });
  };
  return { viewCard } as CardApi;
}

function sessionWith(permissions: readonly string[]): Session {
  const workspace = { id: WORKSPACE_ID, name: 'Operações', permissions };
  return {
    status: 'ready',
    user: { displayName: 'Ana', personId: ME },
    permissions: new Set(permissions),
    workspaces: [workspace],
    activeWorkspace: workspace,
    reload: () => undefined,
  };
}

/** Duas tarefas abertas, sem responsável e livres: a aprovação do contrato, com campo e exceção, e um chamado. */
export function seededTasks(): FakeTaskApi {
  return fakeTaskApi([
    fakeTask({
      taskId: 'run-1.a-1',
      boardId: 'board-1',
      cardId: 'c-1',
      processId: 'p-1',
      processVersion: 2,
      stepName: 'Revisar contrato',
      nodeKind: 'approval',
      fields: [{ id: 'f-1', label: 'Parecer', type: 'text', required: true }],
      exceptions: [
        { id: 'e-1', name: 'Documento ilegível', interrupting: true },
      ],
    }),
    fakeTask({
      taskId: 'run-2.a-1',
      boardId: 'board-2',
      cardId: 'c-sumiu',
      stepName: 'Atender chamado',
    }),
  ]);
}

export interface RenderParams {
  readonly tasks?: FakeTaskApi;
  readonly permissions?: readonly string[];
  /** Os papéis, os agrupamentos e os membros do espaço; por padrão, `DIRECTORY`. */
  readonly directory?: DirectoryDetails;
}

export interface RenderedInbox {
  readonly tasks: FakeTaskApi;
  /** Quantas vezes a caixa leu o espaço no `access`. */
  readonly directoryReads: () => number;
}

/** A caixa sobre o `task`, o `board`, o `process` e o `access` simulados, para a pessoa `ME`. */
export function renderInbox(params: RenderParams = {}): RenderedInbox {
  const tasks = params.tasks ?? seededTasks();
  const api: PanelApi = {
    board: boardApi(),
    cards: cardApi(),
    processes: fakeProcessApi([{ id: 'p-1', name: 'Contratos' }]),
    bindings: {} as BindingApi,
    tasks,
    runs: {} as RunApi,
    connections: {} as ConnectionApi,
    automations: {} as AutomationApi,
    webhooks: {} as PanelApi['webhooks'],
    inboundIntegrations: {} as PanelApi['inboundIntegrations'],
    migrations: {} as PanelApi['migrations'],
    assistance: createFakeAssistanceApi(),
    explanations: {} as PanelApi['explanations'],
  };
  const permissions = params.permissions ?? ['tasks:read', 'tasks:complete'];
  const workspace = vi.fn(() =>
    Promise.resolve(succeeded(params.directory ?? DIRECTORY)),
  );
  render(
    <SessionProvider value={sessionWith(permissions)}>
      <PanelApiProvider value={api}>
        <SwitchGuardProvider>
          <TaskInbox people={{ workspace }} />
        </SwitchGuardProvider>
      </PanelApiProvider>
    </SessionProvider>,
  );
  return { tasks, directoryReads: () => workspace.mock.calls.length };
}

export function row(name: RegExp): HTMLElement {
  return within(screen.getByRole('table')).getByRole('row', { name });
}
