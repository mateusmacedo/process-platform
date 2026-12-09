import {
  fireEvent,
  type RenderResult,
  render,
  screen,
  waitFor,
} from '@testing-library/react';

import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { PlanOfDocumentProvider } from '@/shared/process/plan-of-document-context';

import { planOfDocument } from '../processos/version-plan';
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
  /** O serviço de processos; sem ele, a tela não lê processos. */
  readonly processes?: PanelApi['processes'];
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
    processes: options.processes ?? ({} as PanelApi['processes']),
  };
  return render(
    <SessionProvider value={options.session ?? serviceSession()}>
      <PanelApiProvider value={panelApi}>
        <PlanOfDocumentProvider value={planOfDocument}>
          <BoardWorkspace people={service.people} />
        </PlanOfDocumentProvider>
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
