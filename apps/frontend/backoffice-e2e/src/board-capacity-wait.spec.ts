import { expect } from '@playwright/test';

import {
  bindingItem,
  bindingsField,
  linkProcess,
  openBoardSettings,
} from './support/binding-screen';
import { card, cardTitles, lane, openBoard } from './support/board-screen';
import {
  MAIN_BOARD_ID,
  MAIN_BOARD_NAME,
} from './support/board-service/baseline';
import { currentBindings } from './support/board-service/bindings';
import { expireCapacityWait } from './support/board-service/capacity-waits';
import type { BoardWorld } from './support/board-service/world';
import { seedBinding } from './support/board-setup';
import {
  openCardProcess,
  runStep,
  situationTitle,
} from './support/card-process-screen';
import {
  EXAMPLE_PROCESS,
  initialProcess,
  MAIN_PROCESS_ID,
  withMilestone,
} from './support/process-documents';
import { type SessionFixtures, test } from './support/session-test';

const ORDER_ID = 'order-1';
const ORDER = 'Pedido 1';
const HOLDER = 'Ocupante';
const REVIEW_ID = 'review';
const REVIEW_LANE = 'Em análise';
const DONE_LANE = 'Concluído';
const MILESTONE = 'Análise';
const FIRST_STEP = 'Primeira etapa';
const WAITING = 'Aguardando vaga';
const EXPIRED = 'Vaga não abriu no prazo';
const AT_CAPACITY = 'Quando a coluna do marco estiver cheia';

type FullColumnParams = Pick<SessionFixtures, 'board' | 'processes' | 'runs'>;

/**
 * "Em análise" cheia pelo limite rígido de um cartão, o vínculo que espera a vaga e a execução do "Pedido 1" já pedindo
 * o marco que leva o cartão para lá; depois do marco, o roteiro abre a "Primeira etapa".
 */
function startWaitingForSlot({ board, processes, runs }: FullColumnParams) {
  board.seedBoard({
    id: MAIN_BOARD_ID,
    name: MAIN_BOARD_NAME,
    codePrefix: 'QD',
    columns: [
      { id: 'todo', name: 'A fazer', cards: [{ id: ORDER_ID, title: ORDER }] },
      {
        id: REVIEW_ID,
        name: REVIEW_LANE,
        wip: { limit: 1, strict: true },
        cards: [{ id: 'holder', title: HOLDER }],
      },
      { id: 'done', name: DONE_LANE },
    ],
  });
  processes.seed(
    withMilestone({
      seed: initialProcess(),
      nodeId: 'task-1',
      milestone: MILESTONE,
    }),
  );
  runs.script({
    processId: MAIN_PROCESS_ID,
    stops: [[{ step: 'task-1', milestone: MILESTONE }], ['task-1']],
  });
  seedBinding({
    board,
    binding: {
      triggerColumnId: 'todo',
      processId: MAIN_PROCESS_ID,
      milestones: [{ milestone: MILESTONE, columnId: REVIEW_ID }],
      onAutomatedMoveAtCapacity: 'wait',
    },
  });
  runs.startOnCard({ cardId: ORDER_ID, bindingKey: MAIN_PROCESS_ID });
}

/** Quantas vezes o "Pedido 1" entrou em "Em análise", pelo histórico do card. */
function entriesIntoReview(board: BoardWorld): number {
  const moves = board
    .activityOf(ORDER_ID)
    .filter(
      (entry) =>
        entry.type === 'card.moved.v1' && entry.body.toColumnId === REVIEW_ID,
    );
  return moves.length;
}

test.describe('quadro kanban: espera por vaga na coluna do marco', () => {
  test('com a coluna do marco cheia, o cartão fica onde está, aguardando vaga, com a ocupação e o limite na seção', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    startWaitingForSlot({ board, processes, runs });

    await openBoard(page);

    await expect(card(page, ORDER)).toContainText(WAITING);
    await expect(cardTitles(page, 'A fazer')).toHaveText([ORDER]);
    const section = await openCardProcess({ page, cardTitle: ORDER });
    await expect(
      situationTitle(section, 'Aguardando vaga na coluna'),
    ).toBeVisible();
    await expect(section).toContainText(
      `O processo pediu ao quadro para levar o cartão ao marco "${MILESTONE}", e a coluna "${REVIEW_LANE}" (1 de 1 cartão) está cheia.`,
    );
    await expect(section).toContainText('Na fila desde:');
    await expect(section).toContainText('Prazo da espera:');
    await expect(
      section.getByRole('button', { name: 'Tentar de novo' }),
    ).toHaveCount(0);
  });

  test('mover o cartão que ocupa a vaga faz o cartão do processo entrar uma vez e o processo seguir', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    startWaitingForSlot({ board, processes, runs });
    await openBoard(page);

    await card(page, HOLDER).dragTo(lane(page, DONE_LANE));

    await expect
      .poll(() => board.cardTitles({ columnName: REVIEW_LANE }))
      .toEqual([ORDER]);
    await expect.poll(() => runs.openStepNames(ORDER_ID)).toEqual([FIRST_STEP]);
    expect(entriesIntoReview(board)).toBe(1);
    await openBoard(page);
    await expect(cardTitles(page, REVIEW_LANE)).toHaveText([ORDER]);
    await expect(card(page, ORDER)).not.toContainText(WAITING);
    const section = await openCardProcess({ page, cardTitle: ORDER });
    await expect(runStep({ section, name: FIRST_STEP })).toBeVisible();
    await expect(section).toContainText(
      `Marco "${MILESTONE}" aplicado: o cartão mudou de coluna`,
    );
  });

  test('vencido o prazo, o cartão mostra a falha, e "Tentar de novo" devolve a espera à fila', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    startWaitingForSlot({ board, processes, runs });
    expireCapacityWait({ world: board, cardId: ORDER_ID });
    await openBoard(page);

    await expect(card(page, ORDER)).toContainText(EXPIRED);
    const section = await openCardProcess({ page, cardTitle: ORDER });
    await expect(situationTitle(section, EXPIRED)).toBeVisible();
    await section.getByRole('button', { name: 'Tentar de novo' }).click();

    await expect(
      situationTitle(section, 'Aguardando vaga na coluna'),
    ).toBeVisible();
    await expect(card(page, ORDER)).toContainText(WAITING);
    await expect
      .poll(
        () =>
          board.card({ workspaceId: board.workspaceId, cardId: ORDER_ID })
            .capacityWait?.state,
      )
      .toBe('waiting');
  });

  test('o vínculo novo propõe esperar uma vaga, grava a opção escolhida e a mantém ao alterar', async ({
    page,
    board,
    processes,
  }) => {
    processes.seed(
      withMilestone({
        seed: initialProcess(),
        nodeId: 'task-1',
        milestone: MILESTONE,
      }),
    );
    await openBoard(page);
    const settings = await openBoardSettings(page);
    const bindings = bindingsField(settings);
    await bindings.getByRole('button', { name: 'Vincular processo' }).click();
    const draft = bindings.getByRole('group', { name: 'Vínculo novo' });
    await expect(draft.getByLabel(AT_CAPACITY)).toHaveValue('wait');
    await draft.getByRole('button', { name: 'Cancelar' }).click();

    await linkProcess({
      bindings,
      triggerLane: 'Em andamento',
      processName: EXAMPLE_PROCESS,
      milestone: { name: MILESTONE, lane: DONE_LANE },
      atCapacity: 'Passar do limite',
    });

    const title = `${EXAMPLE_PROCESS}, versão 1`;
    const item = bindingItem(bindings, title);
    await expect(item).toContainText(`${AT_CAPACITY}: passar do limite.`);
    await expect
      .poll(() => {
        const boardRecord = board.board({
          workspaceId: board.workspaceId,
          boardId: MAIN_BOARD_ID,
        });
        return currentBindings(boardRecord)[0]?.onAutomatedMoveAtCapacity;
      })
      .toBe('exceed');
    await item
      .getByRole('button', { name: `Alterar o vínculo: ${title}` })
      .click();
    const change = bindings.getByRole('group', { name: 'Alterar o vínculo' });
    await expect(change.getByLabel(AT_CAPACITY)).toHaveValue('exceed');
  });
});
