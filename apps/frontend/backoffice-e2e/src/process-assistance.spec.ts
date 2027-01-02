import { expect, type Page } from '@playwright/test';

import type { ProposedPart } from './support/assistance-service/suggestion-store';
import { OTHER_PERSON } from './support/board-service/baseline';
import {
  BOARD_STEP,
  openOrderEditor,
  seedOrderProcess,
} from './support/process-assisted-rules/order-process';
import {
  applyButton,
  connections,
  proposal,
  waitForRequest,
} from './support/process-description/screen';
import { nodes, toolbar } from './support/process-editor-screen';
import {
  BOARD_PERMISSIONS,
  E2E_WORKSPACE,
  memberSession,
  test,
} from './support/session-test';

const INSTRUCTION = 'Sem a diretoria: o valor alto termina como recusado';
const OUT_OF_REACH = 'Não há atividade que faça a compra sozinha.';
const BLOCKS = 7;
const CONNECTIONS = 6;

function operation(said: Readonly<Record<string, unknown>>): ProposedPart {
  return {
    kind: 'operation',
    understanding: '',
    sourceExcerpt: '',
    content: { operations: [said] },
  };
}

const WITHOUT_THE_BOARD = [
  operation({
    type: 'reconnect',
    edgeId: 'range-alto-board',
    targetId: 'end',
  }),
  operation({ type: 'removeStep', nodeId: 'board' }),
  operation({ type: 'setOutcome', nodeId: 'end', value: 'rejected' }),
];

const LIMITATION: ProposedPart = {
  kind: 'explanation',
  understanding: '',
  sourceExcerpt: '',
  content: {
    explanation: { text: '', references: [], limitations: [OUT_OF_REACH] },
  },
};

function assistanceButton(page: Page) {
  return toolbar(page).getByRole('button', { name: 'Assistência' });
}

function instruction(page: Page) {
  return page.getByRole('textbox', { name: 'O que mudar no processo' });
}

test.describe('assistência no processo aberto', () => {
  test.use({ viewport: { width: 1600, height: 1000 } });

  test('muda o processo salvo, mostra o que sai, desfaz de uma vez e aceita outra instrução', async ({
    page,
    assistance,
    processes,
    realtime,
  }) => {
    assistance.seedSettings(E2E_WORKSPACE.id, {
      enabled: true,
      provider: 'anthropic',
    });
    seedOrderProcess({ processes });
    await openOrderEditor(page);
    await assistanceButton(page).click();
    await expect(instruction(page)).toBeFocused();
    await instruction(page).fill(INSTRUCTION);
    await page.getByRole('button', { name: 'Gerar proposta' }).click();
    await waitForRequest({ assistance, realtime, count: 1 });
    expect(assistance.suggestions.latest().request).toMatchObject({
      intent: 'changeProcess',
      text: INSTRUCTION,
    });

    for (const part of [...WITHOUT_THE_BOARD, LIMITATION]) {
      await assistance.suggestions.deliver(part);
    }
    await assistance.suggestions.finish();

    await expect(proposal(page)).toContainText(`${BOARD_STEP}: Bloco`);
    await expect(proposal(page)).toContainText('Removido');
    await expect(proposal(page)).toContainText('Recusado');
    await expect(page.getByText(OUT_OF_REACH)).toBeVisible();
    await applyButton(page).click();

    await expect(
      page.getByText('Mudança aplicada ao rascunho.', { exact: false }),
    ).toBeVisible();
    await expect(nodes(page)).toHaveCount(BLOCKS - 1);
    await expect(connections(page)).toHaveCount(CONNECTIONS - 1);
    await expect(instruction(page)).toHaveValue('');

    await toolbar(page).getByRole('button', { name: 'Desfazer' }).click();
    await expect(nodes(page)).toHaveCount(BLOCKS);
    await expect(connections(page)).toHaveCount(CONNECTIONS);

    await instruction(page).fill('Chame a compra de Pagar');
    await page.getByRole('button', { name: 'Gerar proposta' }).click();
    await waitForRequest({ assistance, realtime, count: 2 });
    await assistance.suggestions.deliver(
      operation({ type: 'renameStep', nodeId: 'buy', label: 'Pagar' }),
    );
    await assistance.suggestions.finish();
    await expect(proposal(page)).toContainText('Comprar: Nome');
  });

  test('com a operação assistida desligada no espaço, o botão não aparece', async ({
    page,
    assistance,
    processes,
  }) => {
    seedOrderProcess({ processes });
    await openOrderEditor(page);

    await expect.poll(() => assistance.reads).toContain(E2E_WORKSPACE.id);
    await expect(assistanceButton(page)).toHaveCount(0);
  });

  test('quem só lê os processos não vê o botão', async ({
    page,
    assistance,
    processes,
    signIn,
  }) => {
    assistance.seedSettings(E2E_WORKSPACE.id, {
      enabled: true,
      provider: 'anthropic',
    });
    await signIn(
      memberSession({
        person: OTHER_PERSON,
        permissions: [...BOARD_PERMISSIONS, 'processes:read'],
      }),
    );
    seedOrderProcess({ processes });
    await openOrderEditor(page);

    await expect(toolbar(page)).toBeVisible();
    await expect(assistanceButton(page)).toHaveCount(0);
  });
});
