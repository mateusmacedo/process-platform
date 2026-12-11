import { expect } from '@playwright/test';

import {
  bindingItem,
  bindingsField,
  openBoardSettings,
} from './support/binding-screen';
import { card, lane, openBoard } from './support/board-screen';
import { MAIN_BOARD_ID } from './support/board-service/baseline';
import {
  addBindingVersion,
  currentBindings,
} from './support/board-service/bindings';
import { seedBinding } from './support/board-setup';
import { EXAMPLE_PROCESS, MAIN_PROCESS_ID } from './support/process-documents';
import { test } from './support/session-test';

const BINDING_TITLE = `${EXAMPLE_PROCESS}, versão 1`;
const DONE_LANE = 'Concluído';

test.describe('configurar quadro: processos vinculados', () => {
  test.beforeEach(({ board }) => {
    seedBinding({
      board,
      binding: { triggerColumnId: 'doing', processId: MAIN_PROCESS_ID },
    });
  });

  test('altera o vínculo, que passa à versão 2, e o remove depois da confirmação', async ({
    page,
    board,
    runs,
  }) => {
    await openBoard(page);
    const settings = await openBoardSettings(page);
    const bindings = bindingsField(settings);
    const item = bindingItem(bindings, BINDING_TITLE);
    await expect(item).toContainText('Vínculo na versão 1');

    await item
      .getByRole('button', { name: `Alterar o vínculo: ${BINDING_TITLE}` })
      .click();
    const form = bindings.getByRole('group', { name: 'Alterar o vínculo' });
    await form
      .getByLabel('Coluna de início')
      .selectOption({ label: DONE_LANE });
    await form.getByRole('button', { name: 'Ativar vínculo' }).click();

    await expect(bindings).toContainText(
      'Vínculo ativado na versão 2. Os cartões que já seguem o processo continuam na versão em que começaram.',
    );
    await expect(item).toContainText('Vínculo na versão 2');
    await expect(item).toContainText(
      `Começa quando uma pessoa põe um cartão de qualquer tipo em ${DONE_LANE}.`,
    );

    const remove = item.getByRole('button', {
      name: `Remover o vínculo: ${BINDING_TITLE}`,
    });
    await remove.click();
    const question = item.getByRole('group', {
      name: /^Remover este vínculo\?/,
    });
    await question.getByRole('button', { name: 'Cancelar' }).click();
    await expect(question).toHaveCount(0);
    await expect(item).toBeVisible();

    await remove.click();
    await question.getByRole('button', { name: 'Remover vínculo' }).click();

    await expect(bindings).toContainText(
      'Vínculo removido. Os cartões que já seguem o processo continuam na versão em que começaram.',
    );
    await expect(bindings).toContainText(
      'Nenhum processo vinculado ao quadro.',
    );
    await settings.getByRole('button', { name: 'Salvar' }).click();
    await expect(settings).toBeHidden();

    await card(page, 'Item 1').dragTo(lane(page, DONE_LANE));
    await expect
      .poll(() => board.cardTitles({ columnName: DONE_LANE }))
      .toEqual(['Item 1']);
    expect(runs.lifecycleOf('item-1')).toBeUndefined();
    await expect(card(page, 'Item 1')).not.toContainText(
      'Início do processo pendente',
    );
  });

  test('a remoção do vínculo que outra pessoa mudou é recusada, e a lista mostra a versão nova', async ({
    page,
    board,
  }) => {
    await openBoard(page);
    const settings = await openBoardSettings(page);
    const bindings = bindingsField(settings);
    const item = bindingItem(bindings, BINDING_TITLE);
    await expect(item).toContainText('Vínculo na versão 1');
    const boardRecord = board.board({
      workspaceId: board.workspaceId,
      boardId: MAIN_BOARD_ID,
    });
    const current = currentBindings(boardRecord)[0];
    addBindingVersion({
      world: board,
      board: boardRecord,
      binding: { ...current, version: 2, guardedColumnIds: ['done'] },
    });

    await item
      .getByRole('button', { name: `Remover o vínculo: ${BINDING_TITLE}` })
      .click();
    await item
      .getByRole('group', { name: /^Remover este vínculo\?/ })
      .getByRole('button', { name: 'Remover vínculo' })
      .click();

    await expect(
      bindings.getByRole('alert').filter({
        hasText:
          'Este item mudou em outro lugar depois que você o abriu. A tela já mostra a versão atual; faça a mudança de novo.',
      }),
    ).toBeVisible();
    await expect(item).toContainText('Vínculo na versão 2');
    await expect(item).toContainText(`Colunas protegidas: ${DONE_LANE}.`);
  });
});
