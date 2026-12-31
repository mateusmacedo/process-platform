import {
  fireEvent,
  type RenderResult,
  render,
  screen,
  waitFor,
} from '@testing-library/react';
import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import { createFakeAssistanceApi } from '@/shared/api/assistance-api-fake';
import type { AutomationApi } from '@/shared/api/automation-api';
import { fakeBindingApi } from '@/shared/api/binding-api-fake';
import { fakeConnectionApi } from '@/shared/api/connection-api-fake';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { fakeRunApi } from '@/shared/api/run-api-fake';
import { fakeTaskApi } from '@/shared/api/task-api-fake';

import { BoardWorkspace } from './board-workspace';
import {
  type BoardSeed,
  CURRENT_PERSON_ID,
  createFakeBoardService,
  type FakeBoardService,
} from './store/board-service-test-kit';

export const WORKSPACE_ID = 'w-1';

/** A sessão de quem usa o quadro no workspace ativo, como a pessoa do serviço simulado. */
export function serviceSession(): Session {
  const permissions = ['boards:read', 'boards:create', 'boards:update'];
  const workspace = { id: WORKSPACE_ID, name: 'Operações', permissions };
  return {
    status: 'ready',
    user: { displayName: 'Ana', personId: CURRENT_PERSON_ID },
    permissions: new Set(permissions),
    workspaces: [workspace],
    activeWorkspace: workspace,
    reload: () => undefined,
  };
}

/** O serviço simulado com os quadros semeados, na ordem dada. */
export function serviceWith(...boards: readonly BoardSeed[]): FakeBoardService {
  const service = createFakeBoardService();
  for (const board of boards) {
    service.seed(board);
  }
  return service;
}

export interface ServiceWorkspaceOptions {
  /** O serviço de processos; sem ele, um serviço sem processos. */
  readonly processes?: PanelApi['processes'];
  /** Os vínculos do `board`; sem eles, um quadro sem vínculos. */
  readonly bindings?: PanelApi['bindings'];
  /** O serviço de tarefas; sem ele, um serviço sem tarefas. */
  readonly tasks?: PanelApi['tasks'];
  /** As execuções do serviço `run`; por padrão, nenhuma. */
  readonly runs?: PanelApi['runs'];
  /** Sem ela, a sessão de quem usa o quadro no workspace ativo. */
  readonly session?: Session;
}

/** A tela dos quadros com a API ligada, sobre o serviço simulado. */
export interface RenderServiceWorkspaceParams extends ServiceWorkspaceOptions {
  readonly service: FakeBoardService;
}

export function renderServiceWorkspace(
  params: RenderServiceWorkspaceParams,
): RenderResult {
  const { service, ...options } = params;
  const panelApi: PanelApi = {
    board: service.board,
    cards: service.cards,
    processes: options.processes ?? fakeProcessApi(),
    bindings: options.bindings ?? fakeBindingApi(),
    tasks: options.tasks ?? fakeTaskApi(),
    runs: options.runs ?? fakeRunApi(),
    connections: fakeConnectionApi(),
    automations: {} as AutomationApi,
    webhooks: {} as PanelApi['webhooks'],
    inboundIntegrations: {} as PanelApi['inboundIntegrations'],
    migrations: {} as PanelApi['migrations'],
    assistance: createFakeAssistanceApi(),
    explanations: {} as PanelApi['explanations'],
  };
  return render(
    <SessionProvider value={options.session ?? serviceSession()}>
      <PanelApiProvider value={panelApi}>
        <SwitchGuardProvider>
          <BoardWorkspace people={service.people} />
        </SwitchGuardProvider>
      </PanelApiProvider>
    </SessionProvider>,
  );
}

/** O texto que a tela mostra enquanto uma leitura não chega: o quadro, os cards de uma coluna, os detalhes, os processos. */
const STILL_READING = /^Carregando/;

/** Espera a tela não mostrar mais nenhuma leitura em andamento. */
export async function readingsDone(): Promise<void> {
  await waitFor(() => {
    expect(screen.queryAllByText(STILL_READING)).toEqual([]);
  });
}

/** Espera o quadro aberto na tela, com todas as leituras dele terminadas. */
export async function boardOnScreen(): Promise<void> {
  await waitFor(() => {
    screen.getByRole('status', { name: 'Avisos do quadro' });
    expect(screen.queryAllByText(STILL_READING)).toEqual([]);
  });
}

/** Abre o painel de detalhes do card pelo título e espera as leituras dele. */
export async function openServiceCard(title: string): Promise<HTMLElement> {
  fireEvent.click(screen.getByRole('button', { name: title }));
  const panel = await screen.findByRole('dialog', { name: 'Detalhes do card' });
  await readingsDone();
  return panel;
}
