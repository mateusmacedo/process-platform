import { act, fireEvent, render, screen, within } from '@testing-library/react';

import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeDefinitionsApi } from '@/shared/process/definitions-api-fake';
import { linearPlan } from '@/shared/process/engine-test-plans';
import type { ProcessRun } from '@/shared/process/run';

import { BoardWorkspace } from './board-workspace';
import { sampleLanes } from './model/sample-board';
import { activeStep, boardRunning, processSection } from './process-test-kit';
import {
  createFakeBoardService,
  type FakeBoardService,
} from './store/board-service-test-kit';
import { openCard } from './stored-board-test-kit';
import { RUN_NOT_SAVED } from './use-run-diagram';

const NOT_SAVED_NOTICE =
  /As últimas mudanças ainda não foram gravadas no servidor/;
const WORKSPACE = { id: 'w-1', name: 'Operações', permissions: [] };
const SESSION: Session = {
  status: 'ready',
  user: { displayName: 'Ana' },
  permissions: new Set(),
  workspaces: [WORKSPACE],
  activeWorkspace: WORKSPACE,
  reload: () => undefined,
};

/** O que o navegador faria com cada clique num link, na ordem: `true` quando seguiria o endereço. */
let followed: boolean[] = [];

function recordLinkClick(event: MouseEvent): void {
  if (!(event.target instanceof Element) || !event.target.closest('a')) {
    return;
  }
  followed.push(!event.defaultPrevented);
  // NOTE: o jsdom não navega e reclama quando tentam; o clique é segurado aqui, depois de a tela já ter decidido.
  event.preventDefault();
}

/** Põe no serviço o quadro principal, com o card `c1` (Card c1) no começo do processo em linha. */
async function seedRunningBoard(service: FakeBoardService): Promise<void> {
  const board = boardRunning(linearPlan);
  service.seed({
    id: 'b-1',
    name: 'Principal',
    columns: board.lanes.map((lane) => ({
      id: lane.id,
      name: lane.title,
      cards: lane.cards.map((card) => ({ id: card.id, title: card.title })),
    })),
  });
  await service.cards.storeCardLegacy({
    workspaceId: WORKSPACE.id,
    cardId: 'c1',
    field: 'process',
    value: board.lanes[0]?.cards[0]?.process ?? null,
    idempotencyKey: 'seed-process',
  });
  await service.board.storeLegacyBindings({
    workspaceId: WORKSPACE.id,
    boardId: 'b-1',
    value: { startBindings: [], processes: board.processes ?? [] },
    idempotencyKey: 'seed-bindings',
  });
}

/** Deixa o React aplicar o que as respostas do serviço simulado mudaram. */
async function settle(): Promise<void> {
  for (let round = 0; round < 5; round += 1) {
    await act(() => Promise.resolve());
  }
}

/** Abre o quadro que vem do serviço e, nele, o card `c1`, com a seção "Processo" já lida. */
async function openRunningCard(): Promise<FakeBoardService> {
  const service = createFakeBoardService();
  await seedRunningBoard(service);
  const panelApi: PanelApi = {
    boards: {} as never,
    board: service.board,
    cards: service.cards,
    processDefinitions: fakeDefinitionsApi(),
  };
  render(
    <SessionProvider value={SESSION}>
      <PanelApiProvider value={panelApi}>
        <BoardWorkspace sampleLanes={sampleLanes} people={service.people} />
      </PanelApiProvider>
    </SessionProvider>,
  );
  await settle();
  openCard('Card c1');
  await settle();
  return service;
}

async function completeStepA(): Promise<void> {
  fireEvent.click(
    within(activeStep('a')).getByRole('button', { name: 'Concluir etapa' }),
  );
  await settle();
}

function diagramLink(): HTMLElement {
  return within(processSection()).getByRole('link', { name: 'Ver diagrama' });
}

/** Etapas que o serviço tem como resolvidas na execução do card `c1`. */
async function serviceStepsDone(
  service: FakeBoardService,
): Promise<readonly string[]> {
  const result = await service.cards.viewCard({
    workspaceId: WORKSPACE.id,
    cardId: 'c1',
  });
  const run = (
    result.ok ? result.value.legacyProcess : null
  ) as ProcessRun | null;
  const steps = run?.log.filter((event) => event.kind === 'step') ?? [];
  return steps.map((event) => event.label);
}

function leavePage(): boolean {
  const leaving = new Event('beforeunload', { cancelable: true });
  window.dispatchEvent(leaving);
  return leaving.defaultPrevented;
}

describe('ServiceKanbanBoard: processo no card e diagrama', () => {
  beforeEach(() => {
    followed = [];
    localStorage.clear();
    window.history.replaceState(null, '', '/quadro');
    document.addEventListener('click', recordLinkClick);
  });

  afterEach(() => {
    document.removeEventListener('click', recordLinkClick);
    localStorage.clear();
  });

  it('aponta o diagrama para o quadro e o card que o serviço conhece', async () => {
    await openRunningCard();

    const address = new URL((diagramLink() as HTMLAnchorElement).href);

    expect(address.searchParams.get('ref')).toBe('b-1:c1');
  });

  it('grava a etapa concluída no campo de transição do card antes de abrir o diagrama', async () => {
    const service = await openRunningCard();

    await completeStepA();
    fireEvent.click(diagramLink());
    await settle();

    expect(service.calls.map((call) => call.method)).toContain(
      'storeCardLegacy',
    );
    await expect(serviceStepsDone(service)).resolves.toEqual(['a']);
    expect(followed).toEqual([false, true]);
  });

  it('abre o diagrama sem chamar o serviço quando não há nada por enviar', async () => {
    const service = await openRunningCard();
    const callsBefore = service.calls.length;

    fireEvent.click(diagramLink());
    await settle();

    expect(followed).toEqual([false, true]);
    expect(service.calls).toHaveLength(callsBefore);
  });

  it('não abre o diagrama quando o envio falha, e o link aponta o aviso do quadro', async () => {
    const service = await openRunningCard();
    service.failNext('storeCardLegacy', { kind: 'network' });
    await completeStepA();

    fireEvent.click(diagramLink());
    await settle();

    expect(followed).toEqual([false]);
    expect(within(processSection()).getByRole('alert').textContent).toBe(
      RUN_NOT_SAVED,
    );
    expect(screen.getByText(NOT_SAVED_NOTICE)).toBeTruthy();
    expect(leavePage()).toBe(true);
  });

  it('depois da nova tentativa dar certo, abre o diagrama e deixa sair da página', async () => {
    const service = await openRunningCard();
    service.failNext('storeCardLegacy', { kind: 'network' });
    await completeStepA();
    fireEvent.click(diagramLink());
    await settle();
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    await settle();

    fireEvent.click(diagramLink());
    await settle();

    await expect(serviceStepsDone(service)).resolves.toEqual(['a']);
    expect(followed).toEqual([false, false, true]);
    expect(within(processSection()).queryByRole('alert')).toBeNull();
    expect(leavePage()).toBe(false);
  });
});
