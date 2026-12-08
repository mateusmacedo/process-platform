import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { linearPlan } from '@/shared/process/engine-test-plans';
import type { ProcessRun } from '@/shared/process/run';

import { announcement, renderBoard } from './board-screen-test-kit';
import {
  activeStep,
  boardRunning,
  openProcessOf,
  processSection,
} from './process-test-kit';
import { WORKSPACE_ID } from './service-screen-test-kit';
import type { FakeBoardService } from './store/board-service-test-kit';
import { RUN_NOT_SAVED } from './use-run-diagram';

const NOT_SAVED_NOTICE =
  /As últimas mudanças ainda não foram gravadas no servidor/;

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

/**
 * Abre o quadro que vem do serviço e, nele, o card `c1` no começo do processo em linha, com a seção "Processo" já
 * lida.
 */
async function openRunningCard(): Promise<FakeBoardService> {
  const service = await renderBoard({ board: boardRunning(linearPlan) });
  await openProcessOf('Card c1');
  return service;
}

function clickCompleteStepA(): void {
  fireEvent.click(
    within(activeStep('a')).getByRole('button', { name: 'Concluir etapa' }),
  );
}

async function completeStepA(): Promise<void> {
  clickCompleteStepA();
  await waitFor(() => expect(announcement()).toBe('Etapa a concluída.'));
}

async function completeStepAWithoutSaving(): Promise<void> {
  clickCompleteStepA();
  await screen.findByText(NOT_SAVED_NOTICE);
}

async function notSavedAlert(): Promise<HTMLElement> {
  return within(processSection()).findByRole('alert');
}

async function followedLinks(expected: boolean[]): Promise<void> {
  await waitFor(() => expect(followed).toEqual(expected));
}

function diagramLink(): HTMLElement {
  return within(processSection()).getByRole('link', { name: 'Ver diagrama' });
}

/** Etapas que o serviço tem como resolvidas na execução do card `c1`. */
async function serviceStepsDone(
  service: FakeBoardService,
): Promise<readonly string[]> {
  const result = await service.cards.viewCard({
    workspaceId: WORKSPACE_ID,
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

    await followedLinks([false, true]);
    expect(service.calls.map((call) => call.method)).toContain(
      'storeCardLegacy',
    );
    await expect(serviceStepsDone(service)).resolves.toEqual(['a']);
  });

  it('abre o diagrama sem chamar o serviço quando não há nada por enviar', async () => {
    const service = await openRunningCard();
    const callsBefore = service.calls.length;

    fireEvent.click(diagramLink());

    await followedLinks([false, true]);
    expect(service.calls).toHaveLength(callsBefore);
  });

  it('não abre o diagrama quando o envio falha, e o link aponta o aviso do quadro', async () => {
    const service = await openRunningCard();
    service.failNext({
      method: 'storeCardLegacy',
      failure: { kind: 'network' },
    });
    await completeStepAWithoutSaving();

    fireEvent.click(diagramLink());

    expect((await notSavedAlert()).textContent).toBe(RUN_NOT_SAVED);
    expect(followed).toEqual([false]);
    expect(screen.getByText(NOT_SAVED_NOTICE)).toBeTruthy();
    expect(leavePage()).toBe(true);
  });

  it('depois da nova tentativa dar certo, abre o diagrama e deixa sair da página', async () => {
    const service = await openRunningCard();
    service.failNext({
      method: 'storeCardLegacy',
      failure: { kind: 'network' },
    });
    await completeStepAWithoutSaving();
    fireEvent.click(diagramLink());
    await notSavedAlert();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    );
    await waitFor(() =>
      expect(screen.queryByText(NOT_SAVED_NOTICE)).toBeNull(),
    );

    fireEvent.click(diagramLink());

    await followedLinks([false, false, true]);
    await expect(serviceStepsDone(service)).resolves.toEqual(['a']);
    expect(within(processSection()).queryByRole('alert')).toBeNull();
    expect(leavePage()).toBe(false);
  });
});
