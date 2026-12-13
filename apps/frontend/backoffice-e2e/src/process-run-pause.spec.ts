import { expect } from '@playwright/test';

import {
  announcement,
  cardSection,
  closeCard,
  openBoard,
  openCard,
} from './support/board-screen';
import { baselineBoard } from './support/board-service/baseline';
import { seedBinding, withDoneLane } from './support/board-setup';
import {
  completeStep,
  openCardProcess,
  runStep,
  situationTitle,
} from './support/card-process-screen';
import { EXAMPLE_PROCESS, MAIN_PROCESS_ID } from './support/process-documents';
import { returnToTab } from './support/return-to-tab';
import { test } from './support/session-test';

const CARD = 'Item 4';
const CARD_ID = 'item-4';
const STEP = 'Primeira etapa';
const PAUSED =
  'Pausa pedida. A execução fica pausada quando as etapas em curso chegarem a um ponto seguro; até lá, as etapas não aceitam decisão.';
const RESUMED =
  'Retomada pedida. As etapas voltam a aceitar decisão em instantes.';

test.describe('processos: pausar e retomar a execução', () => {
  test.beforeEach(({ board }) => {
    board.seedBoard(withDoneLane({ seed: baselineBoard(), laneId: 'done' }));
    seedBinding({
      board,
      binding: { triggerColumnId: 'todo', processId: MAIN_PROCESS_ID },
    });
  });

  test('pausada pelo card, a etapa para de aceitar decisão até a retomada', async ({
    page,
    runs,
  }) => {
    runs.startOnCard({ cardId: CARD_ID, bindingKey: MAIN_PROCESS_ID });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });

    await section.getByRole('button', { name: 'Pausar processo' }).click();

    await expect(announcement(page)).toHaveText(PAUSED);
    await expect(situationTitle(section, 'Processo pausado')).toBeVisible();
    await expect(section).toContainText(
      'Alguém pausou o processo: as etapas não aceitam decisão.',
    );
    const step = runStep({ section, name: STEP });
    await expect(
      step.getByRole('button', { name: 'Decidir a etapa' }),
    ).toBeDisabled();
    expect(runs.lifecycleOf(CARD_ID)).toBe('paused');
    expect(runs.world.tasks.map((task) => task.state)).toEqual(['blocked']);

    await section.getByRole('button', { name: 'Retomar processo' }).click();

    await expect(announcement(page)).toHaveText(RESUMED);
    await expect(
      situationTitle(section, 'Aguardando sua decisão'),
    ).toBeVisible();
    await completeStep({ page, section, stepName: STEP });
    await expect(section).toContainText('O processo terminou: Concluído.');
  });

  test('pedida, a pausa fica solicitada e só vale quando as etapas chegam ao ponto seguro', async ({
    page,
    runs,
  }) => {
    runs.holdPauses();
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: MAIN_PROCESS_ID,
    });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });

    await section.getByRole('button', { name: 'Pausar processo' }).click();

    await expect(announcement(page)).toHaveText(PAUSED);
    await expect(situationTitle(section, 'Pausa solicitada')).toBeVisible();
    await expect(section).toContainText(
      'O processo pausa quando as etapas em curso chegarem a um ponto seguro. As etapas já não aceitam decisão.',
    );
    await expect(
      runStep({ section, name: STEP }).getByRole('button', {
        name: 'Decidir a etapa',
      }),
    ).toBeDisabled();
    await expect(
      section.getByRole('button', { name: 'Pausar processo' }),
    ).toBeDisabled();
    await expect(
      section.getByRole('button', { name: 'Retomar processo' }),
    ).toHaveCount(0);
    expect(runs.lifecycleOf(CARD_ID)).toBe('active');
    expect(runs.world.run(runId).pending?.kind).toBe('pause');
    expect(runs.world.tasks.map((task) => task.state)).toEqual(['open']);
    expect(runs.timelineTypes(runId)).not.toContain('run.paused.v1');

    runs.reachSafePoint(runId);
    await returnToTab(page);

    await expect(situationTitle(section, 'Processo pausado')).toBeVisible();
    await expect(situationTitle(section, 'Pausa solicitada')).toHaveCount(0);
    await expect(
      section.getByRole('button', { name: 'Retomar processo' }),
    ).toBeEnabled();
    expect(runs.lifecycleOf(CARD_ID)).toBe('paused');
    expect(runs.world.tasks.map((task) => task.state)).toEqual(['blocked']);
    expect(runs.timelineTypes(runId)).toContain('run.paused.v1');
  });

  test('pausada e retomada pelo diagrama da execução', async ({
    page,
    runs,
  }) => {
    const runId = runs.startOnCard({
      cardId: CARD_ID,
      bindingKey: MAIN_PROCESS_ID,
    });
    await page.goto(`/processos/execucao?run=${runId}`);
    await expect(
      page.getByRole('heading', { level: 2, name: EXAMPLE_PROCESS }),
    ).toBeVisible();

    await page.getByRole('button', { name: 'Pausar processo' }).click();

    await expect(page.getByText(PAUSED)).toBeVisible();
    await expect(page.getByText('Pausada', { exact: true })).toBeVisible();
    await page.getByRole('button', { name: 'Retomar processo' }).click();
    await expect(page.getByText(RESUMED)).toBeVisible();
    await expect(page.getByText('Em andamento', { exact: true })).toBeVisible();
    expect(runs.lifecycleOf(CARD_ID)).toBe('active');
  });

  test('com a execução pausada, o card filho da etapa não vai para a conclusão', async ({
    page,
    board,
    runs,
  }) => {
    runs.startOnCard({ cardId: CARD_ID, bindingKey: MAIN_PROCESS_ID });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: CARD });
    await runStep({ section, name: STEP })
      .getByRole('button', { name: 'Delegar a um cartão filho' })
      .click();
    await page
      .getByRole('dialog', { name: `Delegar a etapa ${STEP}` })
      .getByRole('button', { name: 'Criar cartão filho' })
      .click();
    const details = page.getByRole('dialog', { name: 'Detalhes do card' });
    await expect(details.getByLabel('Título')).toHaveValue(STEP);
    await cardSection(details, 'Etapa do processo')
      .getByRole('button', { name: 'Abrir o cartão dono' })
      .click();
    const parent = cardSection(details, 'Processo');
    await parent.getByRole('button', { name: 'Pausar processo' }).click();
    await expect(situationTitle(parent, 'Processo pausado')).toBeVisible();
    await closeCard(page);

    const child = await openCard(page, STEP);
    await child.getByLabel('Coluna').selectOption({ label: 'Concluído' });

    await expect(
      page.getByText(
        'O processo está pausado: a etapa só anda depois da retomada.',
      ),
    ).toBeVisible();
    expect(board.cardTitles({ columnName: 'Concluído' })).toEqual([]);
    expect(runs.openStepNames(CARD_ID)).toEqual([]);
  });
});
