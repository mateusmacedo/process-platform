import { expect, type Page } from '@playwright/test';

import { cardTitles, openBoard, openCard } from './support/board-screen';
import { baselineBoard } from './support/board-service/baseline';
import {
  seedBinding,
  withCardFields,
  withDoneLane,
} from './support/board-setup';
import { MAIN_PROCESS_ID } from './support/process-documents';
import { test } from './support/session-test';

const RULES = [
  'Card pai espera os filhos',
  'Card pai acompanha os filhos',
  'Conclusão espera o processo',
  'Processo concluído conclui o card',
  'Conclusão espera as dependências',
  'Card filho herda do pai',
];
const LOCKED_RULES = RULES.slice(0, 5);
const DONE_LANE = 'Concluído';
const CARD_BLOCKED =
  'O cartão não pode ir para a coluna de conclusão enquanto tiver bloqueios, filhos pendentes ou a etapa delegada ainda pedir dados.';

async function openSettings(page: Page) {
  await page.getByRole('button', { name: 'Configurar quadro' }).click();
  return page.getByRole('dialog', { name: 'Configurar quadro' });
}

test.describe('quadro kanban: regras do quadro', () => {
  test('trava as regras que dependem da coluna de conclusão e grava as ligadas', async ({
    page,
    board,
  }) => {
    await openBoard(page);
    const dialog = await openSettings(page);
    const rules = dialog.getByRole('group', { name: 'Regras do quadro' });
    await expect(rules.getByRole('checkbox')).toHaveCount(RULES.length);
    for (const name of LOCKED_RULES) {
      const rule = rules.getByRole('checkbox', { name });
      await expect(rule).toBeDisabled();
      await expect(rule).toHaveAccessibleDescription(
        /Depende da coluna de conclusão: escolha uma acima para usar esta regra\.$/,
      );
    }
    await expect(
      rules.getByRole('checkbox', { name: 'Card filho herda do pai' }),
    ).toBeEnabled();

    await dialog
      .getByLabel('Coluna de conclusão')
      .selectOption({ label: DONE_LANE });
    for (const name of RULES) {
      await expect(rules.getByRole('checkbox', { name })).toBeEnabled();
    }
    await rules
      .getByRole('checkbox', { name: 'Conclusão espera o processo' })
      .check();
    await rules
      .getByRole('checkbox', { name: 'Conclusão espera as dependências' })
      .check();
    await dialog.getByRole('button', { name: 'Salvar' }).click();
    await expect(dialog).toBeHidden();

    await expect
      .poll(() => [...(board.boards[0]?.rules ?? [])].sort())
      .toEqual(['doneWaitsBlockers', 'doneWaitsProcess']);
    expect(board.boards[0]?.doneColumnId).toBe('done');
    await page.reload();
    await expect(cardTitles(page, 'A fazer').first()).toBeVisible();
    const reopened = await openSettings(page);
    await expect(
      reopened.getByRole('checkbox', { name: 'Conclusão espera o processo' }),
    ).toBeChecked();
    await expect(
      reopened.getByRole('checkbox', { name: 'Card pai espera os filhos' }),
    ).not.toBeChecked();
  });

  test('com "Conclusão espera o processo", o serviço recusa levar o card com processo em andamento à conclusão', async ({
    page,
    board,
    runs,
  }) => {
    board.seedBoard(
      withDoneLane({
        seed: baselineBoard(),
        laneId: 'done',
        rules: ['doneWaitsProcess'],
      }),
    );
    seedBinding({
      board,
      binding: { triggerColumnId: 'todo', processId: MAIN_PROCESS_ID },
    });
    runs.startOnCard({ cardId: 'item-4', bindingKey: MAIN_PROCESS_ID });
    await openBoard(page);
    const details = await openCard(page, 'Item 4');

    await details.getByLabel('Coluna').selectOption({ label: DONE_LANE });

    await expect(
      page.getByRole('alert').filter({ hasText: CARD_BLOCKED }),
    ).toBeVisible();
    await expect(cardTitles(page, 'Em andamento')).toHaveText(['Item 4']);
    expect(board.cardTitles({ columnName: DONE_LANE })).toEqual([]);
  });

  test('com "Conclusão espera as dependências", o serviço recusa levar o card bloqueado à conclusão', async ({
    page,
    board,
  }) => {
    const blocked = withCardFields({
      seed: baselineBoard(),
      cardId: 'item-4',
      fields: { blockedBy: ['item-3'] },
    });
    board.seedBoard(
      withDoneLane({
        seed: blocked,
        laneId: 'done',
        rules: ['doneWaitsBlockers'],
      }),
    );
    await openBoard(page);
    const details = await openCard(page, 'Item 4');

    await details.getByLabel('Coluna').selectOption({ label: DONE_LANE });

    await expect(
      page.getByRole('alert').filter({ hasText: CARD_BLOCKED }),
    ).toBeVisible();
    await expect(cardTitles(page, 'Em andamento')).toHaveText(['Item 4']);
    expect(board.cardTitles({ columnName: DONE_LANE })).toEqual([]);
  });
});
