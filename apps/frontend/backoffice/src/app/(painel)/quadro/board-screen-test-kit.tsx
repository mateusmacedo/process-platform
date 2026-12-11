import { fireEvent, screen, within } from '@testing-library/react';

import type { Session } from '@/core/session/session';
import type { PanelApi } from '@/shared/api/panel-api';
import {
  type FakeProcessSeed,
  fakeProcessApi,
} from '@/shared/api/process-api-fake';

import type { Board } from './model/board';
import {
  boardOnScreen,
  renderServiceWorkspace,
  serviceWith,
} from './service-screen-test-kit';
import { boardMembersOf, boardSeedOf } from './store/board-seed-test-data';
import type {
  BoardSeed,
  FakeBoardService,
} from './store/board-service-test-kit';
import type { FakePerson } from './store/fake-board-world';

export interface BoardScreenOptions {
  /** Os processos do serviço de processos; sem eles, o catálogo está vazio. */
  readonly catalog?: readonly FakeProcessSeed[];
  /** Os membros do espaço, que podem ser responsáveis; sem eles, as pessoas do quadro. */
  readonly members?: readonly FakePerson[];
  /** Sem ela, a sessão de quem usa o quadro no workspace ativo. */
  readonly session?: Session;
  /** Outros quadros do espaço, semeados depois do quadro da tela, que continua sendo o aberto. */
  readonly otherBoards?: readonly BoardSeed[];
  /** O serviço de tarefas; sem ele, um serviço sem tarefas. */
  readonly tasks?: PanelApi['tasks'];
  /** As execuções do serviço `run`; por padrão, nenhuma. */
  readonly runs?: PanelApi['runs'];
}

/**
 * Monta a tela dos quadros com a API ligada, sobre o serviço simulado semeado com este quadro (e os outros quadros pedidos), e espera a leitura.
 * Devolve o serviço, para o teste conferir as chamadas, pedir falhas ou mudar o quadro por fora.
 */
export interface RenderBoardParams extends BoardScreenOptions {
  readonly board: Board;
}

export async function renderBoard(
  params: RenderBoardParams,
): Promise<FakeBoardService> {
  const { board, ...options } = params;
  const service = serviceWith(
    boardSeedOf(board),
    ...(options.otherBoards ?? []),
  );
  service.seedMembers(options.members ?? boardMembersOf(board));
  renderServiceWorkspace({
    service,
    processes: fakeProcessApi(options.catalog),
    session: options.session,
    tasks: options.tasks,
    runs: options.runs,
  });
  await boardOnScreen();
  return service;
}

/** O card na visão em colunas. */
export function cardItem(title: string): HTMLElement {
  return screen
    .getByRole('heading', { level: 3, name: title })
    .closest('li') as HTMLElement;
}

export function openCard(title: string): void {
  fireEvent.click(within(cardItem(title)).getByRole('button', { name: title }));
}

export function detailsPanel(): HTMLElement {
  return screen.getByRole('dialog', { name: 'Detalhes do card' });
}

/** Último texto anunciado ao leitor de tela. */
export function announcement(): string | null | undefined {
  return screen.getByRole('status', { name: 'Avisos do quadro' }).textContent;
}

/** Troca a visão pela barra do quadro. */
export function showView(name: 'Quadro' | 'Lista' | 'Etapas'): void {
  fireEvent.click(screen.getByRole('button', { name }));
}

/** Títulos dos cards da tabela, linha a linha, na ordem da tela; cada linha tem um só botão que abre o card. */
export function tableCardTitles(): (string | null)[] {
  const titles = screen
    .getByRole('table')
    .querySelectorAll('tbody [data-card-open]');
  return Array.from(titles, (title) => title.textContent);
}
