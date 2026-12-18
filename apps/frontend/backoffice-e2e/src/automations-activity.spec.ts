import { expect } from '@playwright/test';
import { openBoard, openCard } from './support/board-screen';
import { automationSeed } from './support/board-service/automations';
import { MAIN_BOARD_ID } from './support/board-service/baseline';
import { test } from './support/session-test';

const AUTOMATION_ID = 'aut-atividade';
const NAME = 'Mover ao concluir';

test.describe('automações: atividade do cartão', () => {
  test('o movimento feito por uma automação aparece na atividade com o nome dela', async ({
    page,
    board,
  }) => {
    board.saveAutomation(
      automationSeed({ boardId: MAIN_BOARD_ID, id: AUTOMATION_ID, name: NAME }),
    );
    const card = board.cardByTitle('Item 4');
    if (card === undefined) {
      throw new Error('O cartão "Item 4" não está no quadro de teste.');
    }
    board.recordActivity({
      card,
      type: 'card.moved.v1',
      body: { fromColumnId: 'col-1', toColumnId: 'col-2' },
      automation: { id: AUTOMATION_ID, name: NAME },
    });

    await openBoard(page);
    const details = await openCard(page, 'Item 4');

    await expect(
      details.getByText(`feito pela automação ${NAME},`),
    ).toBeVisible();
  });
});
