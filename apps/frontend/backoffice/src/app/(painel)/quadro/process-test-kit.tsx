import { within } from '@testing-library/react';

import type { FakeProcessSeed } from '@/shared/api/process-api-fake';
import type { ProcessPlan } from '@/shared/process/plan';

import { payloadOfText } from '../processos/document-payload';
import { DOCUMENT_VERSION } from '../processos/model/document';
import { serializeDocument } from '../processos/model/draft';
import { block, link } from '../processos/model/test-graph';
import {
  type BoardScreenOptions,
  detailsPanel,
  openCard,
  renderBoard,
} from './board-screen-test-kit';
import type { Board } from './model/board';
import {
  boardProcess,
  processBoard,
  runningCard,
} from './model/process-test-data';
import { readingsDone } from './service-screen-test-kit';

/** Instante em que os testes de tela do processo acontecem: duas horas depois do início das execuções de teste. */
export const SCREEN_NOW = '2026-11-26T12:00:00.000Z';

/** Fixa o relógio dos testes de tela em `SCREEN_NOW`, sem mexer nos temporizadores, que a espera da tela usa. */
export function freezeClock(): void {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date(SCREEN_NOW));
}

/** Devolve o relógio e limpa o que os testes de tela gravaram no navegador. */
export function releaseClock(): void {
  vi.useRealTimers();
  localStorage.clear();
}

export interface PublishedParams {
  readonly id: string;
  readonly name: string;
  /** Quantas versões o processo tem publicadas; sem valor, uma. */
  readonly versions?: number;
}

/**
 * O desenho publicado nos testes: início, as etapas `a` e `b` e o fim, que o motor compila no mesmo roteiro em linha
 * (início, `a`, `b`, fim) que os testes do quadro seguem.
 */
const PUBLISHED_DOCUMENT =
  payloadOfText(
    serializeDocument({
      version: DOCUMENT_VERSION,
      lanes: [],
      graph: {
        nodes: [
          block({ id: 'start', type: 'start', data: { label: 'Início' } }),
          block({ id: 'a', type: 'task', data: { label: 'a' } }),
          block({ id: 'b', type: 'task', data: { label: 'b' } }),
          block({ id: 'end', type: 'end', data: { label: 'Fim' } }),
        ],
        edges: [
          link({ source: 'start', target: 'a' }),
          link({ source: 'a', target: 'b' }),
          link({ source: 'b', target: 'end' }),
        ],
      },
    }),
  ) ?? {};

/** Processo do serviço com as versões publicadas, todas com o mesmo desenho. */
export function published(params: PublishedParams): FakeProcessSeed {
  const { id, name, versions = 1 } = params;
  return {
    id,
    name,
    document: PUBLISHED_DOCUMENT,
    versions: Array.from({ length: versions }, () => ({
      document: PUBLISHED_DOCUMENT,
    })),
  };
}

/** Quadro de teste com o card `c1` (Card c1) na coluna A fazer, seguindo o roteiro desde o início. */
export function boardRunning(plan: ProcessPlan): Board {
  return processBoard({
    todo: [runningCard({ id: 'c1', plan })],
    processes: [boardProcess(plan)],
  });
}

export function processSection(): HTMLElement {
  return within(detailsPanel()).getByRole('region', { name: 'Processo' });
}

/** Abre o card pelo título e devolve a seção "Processo" dele, com as leituras já terminadas. */
export async function openProcessOf(title: string): Promise<HTMLElement> {
  openCard(title);
  await readingsDone();
  return processSection();
}

/** Monta o quadro do serviço com o card `c1` seguindo o roteiro e abre a seção "Processo" dele. */
export interface RenderRunningParams extends BoardScreenOptions {
  readonly plan: ProcessPlan;
}

export async function renderRunning(
  params: RenderRunningParams,
): Promise<HTMLElement> {
  const { plan, ...options } = params;
  await renderBoard({ board: boardRunning(plan), ...options });
  return openProcessOf('Card c1');
}

/** A etapa ativa de nome dado, na seção "Processo" do card aberto. */
export function activeStep(name: string): HTMLElement {
  return within(processSection()).getByRole('listitem', { name });
}

/** Nomes das etapas ativas, na ordem da tela. */
export function activeStepNames(): (string | null)[] {
  const list = within(processSection()).queryByRole('list', {
    name: 'Etapas em andamento',
  });
  if (!list) {
    return [];
  }
  return within(list)
    .getAllByRole('heading', { level: 4 })
    .map((heading) => heading.textContent);
}
