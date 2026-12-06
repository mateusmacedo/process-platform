import { act, fireEvent, render, screen, within } from '@testing-library/react';

import type { Session } from '@/core/session/session';
import type { PanelApi } from '@/shared/api/panel-api';
import {
  deliveryRun,
  testServiceBoard,
} from '@/shared/process/board-runs-test-kit';
import {
  type FakeServiceBoard,
  serviceCard,
} from '@/shared/process/board-service-records';

import { ServiceProviders, stubWorkspaceMembers } from '../service-test-kit';
import { RunList } from './run-list';

/** Meia hora depois do início das execuções de teste: "Separar", com prazo de 1 hora, ainda está em dia. */
const NOW = '2026-11-26T10:30:00.000Z';

export const SALES_CARD = 'QD-1 Atender o pedido';
export const SUPPORT_CARD = 'QD-9 Trocar o cabo';
export const LOADING = 'Carregando as execuções…';

interface BoardParams {
  readonly id: string;
  readonly name: string;
  readonly cardNumber: number;
  readonly cardTitle: string;
}

/** Quadro do serviço com um card em andamento. */
function boardOf(params: BoardParams): FakeServiceBoard {
  const { id, name, cardNumber, cardTitle } = params;
  const card = serviceCard({
    id: `card-${cardNumber}`,
    number: cardNumber,
    title: cardTitle,
    process: deliveryRun({ name: 'Atendimento' }),
  });
  return testServiceBoard({ id, name, cards: [card] });
}

export const sales = boardOf({
  id: 'board-1',
  name: 'Vendas',
  cardNumber: 1,
  cardTitle: 'Atender o pedido',
});

export const support = boardOf({
  id: 'board-2',
  name: 'Suporte',
  cardNumber: 9,
  cardTitle: 'Trocar o cabo',
});

/** Relógio parado em `NOW` e o BFF dos membros do espaço simulado; `stopRemoteList` desfaz. */
export function startRemoteList(): void {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date(NOW));
  stubWorkspaceMembers([]);
}

export function stopRemoteList(): void {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  window.localStorage.clear();
}

export interface RemoteRunListProps {
  readonly api: PanelApi;
  /** Sem ela, a sessão no workspace do serviço simulado. */
  readonly session?: Session;
}

/** A lista de execuções com a sessão e a API do painel, como o shell a monta. */
export function RemoteRunList({ api, session }: Readonly<RemoteRunListProps>) {
  return (
    <ServiceProviders api={api} session={session}>
      <RunList />
    </ServiceProviders>
  );
}

export function renderList(props: RemoteRunListProps): void {
  render(<RemoteRunList {...props} />);
}

/** O card de cada linha, na ordem da tabela. */
export async function cardsInOrder(): Promise<(string | null)[]> {
  const table = await screen.findByRole('table', {
    name: 'Execuções em andamento',
  });
  const rows = within(table).getAllByRole('row').slice(1);
  const cards: (string | null)[] = [];
  for (const row of rows) {
    const [card] = within(row).getAllByRole('cell');
    cards.push(card.textContent);
  }
  return cards;
}

export async function alertText(): Promise<string | null> {
  return (await screen.findByRole('alert')).textContent;
}

export function retry(): void {
  fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
}

/** A pessoa sai da aba e volta para ela. */
export async function leaveAndComeBack(): Promise<void> {
  await act(async () => {
    fireEvent.blur(window);
    fireEvent.focus(window);
  });
}

/** Deixa as respostas que já estavam a caminho chegarem à tela. */
export async function settle(): Promise<void> {
  await act(async () => {
    await new Promise((done) => setTimeout(done, 0));
  });
}
