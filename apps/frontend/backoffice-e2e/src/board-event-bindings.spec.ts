import { expect } from '@playwright/test';

import {
  bindingItem,
  bindingsField,
  openBoardSettings,
} from './support/binding-screen';
import { openBoard } from './support/board-screen';
import { savedCard, seedBinding } from './support/board-setup';
import {
  openCardProcess,
  startLinkedProcess,
} from './support/card-process-screen';
import { EXAMPLE_PROCESS, MAIN_PROCESS_ID } from './support/process-documents';
import {
  EVENT_STARTS,
  ORDER_MESSAGE,
  ORDER_START,
  processWithEventStarts,
  processWithPlainStarts,
  ROUTINE_START,
  SHOP_START,
  SITE_START,
} from './support/process-start-samples';
import {
  BIRTH_LANE,
  EXAMPLE_BINDING,
  EXAMPLE_BINDING_KEY,
} from './support/process-start-screen';
import { openRun, openRunTimeline } from './support/run-boundaries-screen';
import { test } from './support/session-test';

const STARTS_BY = `${ROUTINE_START} (Tempo); ${ORDER_START} (Mensagem ${ORDER_MESSAGE})`;
const DONE_LANE = 'Concluído';

test.describe('configurar quadro: vínculos por evento', () => {
  test('a lista diz o que começa o processo, os eventos que não viraram cartão e a versão desativada', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    processes.seed(processWithEventStarts({ active: false }));
    runs.starts.report({
      bindingKey: MAIN_PROCESS_ID,
      startName: ROUTINE_START,
      nextAt: '2099-01-05T11:00:00Z',
    });
    runs.starts.report({
      bindingKey: MAIN_PROCESS_ID,
      startName: ORDER_START,
      lastOccurrence: {
        occurredAt: '2026-12-20T12:00:00Z',
        runId: null,
        refusal: 'version-inactive',
      },
    });
    seedBinding({
      board,
      binding: {
        triggerColumnId: 'doing',
        processId: MAIN_PROCESS_ID,
        starts: EVENT_STARTS,
        occurrences: {
          waiting: 1,
          refused: [
            {
              code: 'automation_chain_limit',
              count: 2,
              lastAt: '2026-12-20T12:00:00Z',
            },
          ],
        },
      },
    });

    await openBoard(page);
    const item = bindingItem(
      bindingsField(await openBoardSettings(page)),
      EXAMPLE_BINDING,
    );

    await expect(item).toContainText(
      `Começa sozinho por ${STARTS_BY}, e o cartão nasce em ${BIRTH_LANE}.`,
    );
    await expect(item).toContainText(
      `${ROUTINE_START}: próxima vez em 05/01/2099 às 08:00 (America/Sao_Paulo).`,
    );
    await expect(item).toContainText(
      /Pedido[^:]*: a última vez, em 20\/12\/2026 às \d\d:\d\d, não começou o processo: a versão do processo está desativada\./,
    );
    await expect(item).toContainText(
      '1 evento espera uma vaga na coluna para virar cartão.',
    );
    await expect(item).toContainText(
      '2 eventos não viraram cartão: um processo disparou o outro além de 5 vezes seguidas.',
    );
    await expect(item).toContainText(
      'A versão 1 está desativada e não aceita novos inícios: os eventos não começam o processo.',
    );
    await expect(
      item.getByRole('button', { name: 'Tentar de novo' }),
    ).toHaveCount(0);
  });

  test('alterar a coluna mantém o vínculo por evento', async ({
    page,
    board,
    processes,
  }) => {
    processes.seed(processWithEventStarts({ active: true }));
    seedBinding({
      board,
      binding: {
        triggerColumnId: 'doing',
        processId: MAIN_PROCESS_ID,
        starts: EVENT_STARTS,
      },
    });
    await openBoard(page);
    const bindings = bindingsField(await openBoardSettings(page));
    const item = bindingItem(bindings, EXAMPLE_BINDING);
    await item
      .getByRole('button', { name: `Alterar o vínculo: ${EXAMPLE_BINDING}` })
      .click();

    const form = bindings.getByRole('group', { name: 'Alterar o vínculo' });
    await expect(form.getByLabel('O que começa o processo')).toHaveValue(
      'event',
    );
    await form
      .getByLabel('Coluna em que o cartão nasce')
      .selectOption({ label: DONE_LANE });
    await form.getByRole('button', { name: 'Ativar vínculo' }).click();

    await expect(item).toContainText('Vínculo na versão 2');
    await expect(item).toContainText(
      `Começa sozinho por ${STARTS_BY}, e o cartão nasce em ${DONE_LANE}.`,
    );
  });

  test('o processo que só começa por evento não se inicia à mão, e o cartão diz por quê', async ({
    page,
    board,
    processes,
  }) => {
    processes.seed(processWithEventStarts({ active: true }));
    seedBinding({
      board,
      binding: {
        triggerColumnId: 'doing',
        processId: MAIN_PROCESS_ID,
        starts: EVENT_STARTS,
      },
    });
    await openBoard(page);

    const section = await openCardProcess({ page, cardTitle: 'Item 1' });

    await expect(section).toContainText(
      `${EXAMPLE_BINDING}: só começa por evento, e não à mão. ${STARTS_BY}`,
    );
    await expect(
      section.getByRole('button', { name: 'Iniciar processo' }),
    ).toHaveCount(0);
  });

  test('a versão com dois Inícios sem gatilho pede por qual começa, e a execução entra por ele', async ({
    page,
    board,
    processes,
  }) => {
    processes.seed(processWithPlainStarts());
    await openBoard(page);
    const bindings = bindingsField(await openBoardSettings(page));
    await bindings.getByRole('button', { name: 'Vincular processo' }).click();
    const form = bindings.getByRole('group', { name: 'Vínculo novo' });
    await form
      .getByLabel('Processo', { exact: true })
      .selectOption({ label: EXAMPLE_PROCESS });
    const activate = form.getByRole('button', { name: 'Ativar vínculo' });
    const start = form.getByLabel('Por qual Início começa');
    await expect(start).toContainText(SHOP_START);
    await expect(activate).toBeDisabled();

    await start.selectOption({ label: SITE_START });
    await activate.click();

    await expect(bindingItem(bindings, EXAMPLE_BINDING)).toContainText(
      `Começa pelo Início "${SITE_START}".`,
    );
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: 'Item 1' });
    await startLinkedProcess({
      section,
      binding: `${EXAMPLE_BINDING} (${EXAMPLE_BINDING_KEY})`,
    });
    await expect(section).toContainText('Primeira etapa');
    await openRun(
      page,
      savedCard({ board, cardId: 'item-1' })?.run?.runId ?? '',
    );
    await expect(await openRunTimeline(page)).toContainText(
      `Começou no Início "${SITE_START}"`,
    );
  });
});
