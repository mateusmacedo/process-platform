import { expect } from '@playwright/test';

import {
  bindingItem,
  bindingsField,
  linkProcess,
  openBoardSettings,
} from './support/binding-screen';
import {
  announcement,
  card,
  cardTitles,
  lane,
  openBoard,
} from './support/board-screen';
import { seedBinding } from './support/board-setup';
import {
  completeStep,
  openCardProcess,
  runStep,
  situationTitle,
  startLinkedProcess,
} from './support/card-process-screen';
import {
  EXAMPLE_PROCESS,
  initialProcess,
  MAIN_PROCESS_ID,
  PURCHASE_PROCESS,
  purchaseProcess,
  unpublishedInitialProcess,
  withMilestone,
} from './support/process-documents';
import { test } from './support/session-test';
import { inWorkspace } from './support/workspaces';

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const DOING_LANE = 'Em andamento';
const DONE_LANE = 'Concluído';
const PURCHASE_ID = 'process-purchase';
const EXAMPLE_BINDING = `${EXAMPLE_PROCESS}, versão 1`;
const PURCHASE_BINDING = `${PURCHASE_PROCESS}, versão 1`;
const IN_PROGRESS = 'Processo em curso';

test.describe('quadro kanban: processo vinculado ao quadro', () => {
  test('vincula o processo em "Configurar quadro", e o card levado à coluna de início começa o processo', async ({
    page,
    runs,
  }) => {
    await openBoard(page);
    const settings = await openBoardSettings(page);
    const bindings = bindingsField(settings);
    await expect(bindings).toContainText(
      'Nenhum processo vinculado ao quadro.',
    );

    await linkProcess({
      bindings,
      triggerLane: DOING_LANE,
      processName: EXAMPLE_PROCESS,
    });

    await expect(bindings).toContainText(
      'Vínculo ativado na versão 1. Os cartões que já seguem o processo continuam na versão em que começaram.',
    );
    const linked = bindingItem(bindings, EXAMPLE_BINDING);
    await expect(linked).toContainText('Vínculo na versão 1');
    await expect(linked).toContainText(
      `Começa quando uma pessoa põe um cartão de qualquer tipo em ${DOING_LANE}.`,
    );
    await settings.getByRole('button', { name: 'Salvar' }).click();
    await expect(settings).toBeHidden();

    await card(page, 'Item 1').dragTo(lane(page, DOING_LANE));

    await expect(card(page, 'Item 1')).toContainText(
      'Início do processo pendente',
    );
    await expect
      .poll(() => runs.openStepNames('item-1'))
      .toEqual(['Primeira etapa']);
    const section = await openCardProcess({ page, cardTitle: 'Item 1' });
    await expect(
      situationTitle(section, 'Aguardando sua decisão'),
    ).toBeVisible();
    await expect(section).toContainText(
      `${EXAMPLE_PROCESS}, versão 1, iniciado pela coluna do vínculo.`,
    );
    await expect(runStep({ section, name: 'Primeira etapa' })).toBeVisible();
    await expect(card(page, 'Item 1')).toContainText(IN_PROGRESS);
    await expect(card(page, 'Item 1')).not.toContainText(
      'Início do processo pendente',
    );
    expect(runs.lifecycleOf(CARD_ID)).toBeUndefined();
  });

  test('inicia à mão, pelo painel do card, um processo vinculado ao quadro', async ({
    page,
    board,
    processes,
  }) => {
    processes.seed(purchaseProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: PURCHASE_ID },
    });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await expect(situationTitle(section, 'Movimento salvo')).toBeVisible();
    await expect(section).toContainText(
      'Nenhum processo está em curso neste cartão.',
    );
    await expect(
      section.getByLabel('Iniciar um processo vinculado').getByRole('option'),
    ).toHaveText([PURCHASE_BINDING]);

    await startLinkedProcess({ section, binding: PURCHASE_BINDING });

    await expect(announcement(page)).toHaveText(
      `Início do processo ${PURCHASE_BINDING} pedido.`,
    );
    await expect(
      situationTitle(section, 'Aguardando sua decisão'),
    ).toBeVisible();
    await expect(section).toContainText(
      `${PURCHASE_PROCESS}, versão 1, iniciado à mão no cartão.`,
    );
    const request = runStep({ section, name: 'Preencher o pedido' });
    await expect(
      request.getByRole('button', { name: 'Decidir a etapa' }),
    ).toBeVisible();
    await expect(
      request.getByRole('button', { name: 'Delegar a um cartão filho' }),
    ).toBeVisible();
    await expect(
      section.getByRole('link', { name: 'Ver diagrama da execução' }),
    ).toBeVisible();
  });

  test('a coluna protegida recusa o arraste, e o marco leva o card para ela no fim da etapa', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    processes.seed(
      withMilestone({
        seed: initialProcess(),
        nodeId: 'task-1',
        milestone: 'Entregue',
      }),
    );
    runs.script({
      processId: MAIN_PROCESS_ID,
      stops: [['task-1'], [{ step: 'task-1', milestone: 'Entregue' }]],
    });
    await openBoard(page);
    const settings = await openBoardSettings(page);
    await linkProcess({
      bindings: bindingsField(settings),
      triggerLane: DOING_LANE,
      processName: EXAMPLE_PROCESS,
      milestone: { name: 'Entregue', lane: DONE_LANE },
      guardedLanes: [DONE_LANE],
    });
    await settings.getByRole('button', { name: 'Salvar' }).click();

    await card(page, 'Item 1').dragTo(lane(page, DONE_LANE));
    await expect(
      page.getByRole('alert').filter({
        hasText:
          'A coluna é protegida pelo processo vinculado: o cartão só entra nela levado pelo processo. O que dá para fazer: iniciar o processo no painel do cartão.',
      }),
    ).toBeVisible();
    await expect(cardTitles(page, 'A fazer')).toContainText(['Item 1']);

    await card(page, 'Item 1').dragTo(lane(page, DOING_LANE));
    await expect
      .poll(() => runs.openStepNames('item-1'))
      .toEqual(['Primeira etapa']);
    const section = await openCardProcess({ page, cardTitle: 'Item 1' });
    await completeStep({ page, section, stepName: 'Primeira etapa' });

    await expect
      .poll(() => board.cardTitles({ columnName: DONE_LANE }))
      .toEqual(['Item 1']);
    await expect(section).toContainText('O processo terminou: Concluído.');
    await expect(cardTitles(page, DONE_LANE)).toHaveText(['Item 1']);
    await expect(card(page, 'Item 1')).not.toContainText(IN_PROGRESS);
  });

  test('sem vínculo que valha para o card, a seção orienta a vincular um processo', async ({
    page,
  }) => {
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });

    await expect(section).toContainText(
      'Nenhum processo vinculado ao quadro vale para este cartão. Vincule um processo em "Configurar quadro".',
    );
    await expect(
      section.getByRole('button', { name: 'Iniciar processo' }),
    ).toHaveCount(0);
  });

  test('sem processo publicado, a configuração do quadro leva ao editor de processos', async ({
    page,
    processes,
  }) => {
    processes.seed(unpublishedInitialProcess());
    await openBoard(page);
    const bindings = bindingsField(await openBoardSettings(page));

    await expect(bindings).toContainText(
      'Nenhum processo tem versão publicada. Publique o processo antes de vincular.',
    );
    await expect(
      bindings.getByRole('link', { name: 'Abrir o editor de processos' }),
    ).toHaveAttribute('href', inWorkspace('/processos'));
    await expect(
      bindings.getByRole('button', { name: 'Vincular processo' }),
    ).toHaveCount(0);
  });
});

test.describe('quadro kanban: execução do processo no card', () => {
  test.beforeEach(({ board }) => {
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: MAIN_PROCESS_ID },
    });
  });

  test('mostra o selo do processo no card e na lista', async ({
    page,
    runs,
  }) => {
    runs.startOnCard({ cardId: CARD_ID, bindingKey: MAIN_PROCESS_ID });
    await openBoard(page);

    await expect(card(page, CARD)).toContainText(IN_PROGRESS);
    await expect(card(page, 'Item 3')).not.toContainText(IN_PROGRESS);

    await page.getByRole('button', { name: 'Lista' }).click();
    const table = page.getByRole('table', {
      name: 'Cards do quadro, um por linha',
    });
    await expect(
      table.getByRole('columnheader', { name: 'Processo' }),
    ).toBeVisible();
    await expect(
      table.getByRole('row').filter({ hasText: CARD }),
    ).toContainText(IN_PROGRESS);
    await expect(
      table.getByRole('row').filter({ hasText: 'Item 3' }),
    ).toContainText('—');
  });

  test('cancela o processo depois da confirmação, com o motivo, e desistir mantém o processo', async ({
    page,
    runs,
  }) => {
    runs.startOnCard({ cardId: CARD_ID, bindingKey: MAIN_PROCESS_ID });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    const cancel = section.getByRole('button', { name: 'Cancelar processo' });

    await cancel.click();
    const confirm = page.getByRole('dialog', {
      name: `Cancelar o processo ${EXAMPLE_PROCESS}`,
    });
    await confirm.getByRole('button', { name: 'Manter o processo' }).click();
    await expect(confirm).toBeHidden();
    await expect(runStep({ section, name: 'Primeira etapa' })).toBeVisible();
    expect(runs.lifecycleOf(CARD_ID)).toBe('active');

    await cancel.click();
    await confirm.getByLabel('Motivo (opcional)').fill('Pedido duplicado');
    await confirm.getByRole('button', { name: 'Cancelar processo' }).click();

    await expect(announcement(page)).toHaveText(
      'Cancelamento pedido. O processo encerra quando as etapas a desfazer, se houver, terminarem.',
    );
    await expect(situationTitle(section, 'Movimento salvo')).toBeVisible();
    await expect(section).toContainText(
      'O processo foi cancelado: Pedido duplicado',
    );
    await expect(runStep({ section, name: 'Primeira etapa' })).toHaveCount(0);
    expect(runs.lifecycleOf(CARD_ID)).toBe('closed');
  });

  test('depois do fim do processo, inicia outro processo vinculado no card', async ({
    page,
    board,
    processes,
  }) => {
    processes.seed(purchaseProcess());
    seedBinding({
      board,
      binding: { triggerColumnId: 'done', processId: PURCHASE_ID },
    });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await startLinkedProcess({ section, binding: EXAMPLE_BINDING });
    await completeStep({ page, section, stepName: 'Primeira etapa' });
    await expect(section).toContainText('O processo terminou: Concluído.');

    await expect(situationTitle(section, 'Movimento salvo')).toBeVisible();
    await startLinkedProcess({ section, binding: PURCHASE_BINDING });

    await expect(
      runStep({ section, name: 'Preencher o pedido' }),
    ).toBeVisible();
    await expect(section).toContainText(`${PURCHASE_PROCESS}, versão 1`);
  });
});
