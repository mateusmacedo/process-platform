import { expect } from '@playwright/test';

import { E2E_PERSON } from './support/board-service/baseline';
import { seedBinding } from './support/board-setup';
import { assignCandidates } from './support/execution/task-claims';
import { MAIN_PROCESS_ID } from './support/process-documents';
import { test } from './support/session-test';

const CARD_ID = 'item-1';
const STEP_NAME = 'Primeira etapa';

interface TaskHistoryReads {
  readonly reads: readonly string[];
  readonly taskId: string;
}

// WHY: o e2e sobe o painel com `next dev`, em que o StrictMode do React roda o efeito da leitura duas vezes; o que
// importa é que, depois de abrir, houve leitura e toda leitura é a desta tarefa.
function expectReadsOnlyOf({ reads, taskId }: TaskHistoryReads): void {
  expect(reads.length).toBeGreaterThan(0);
  for (const read of reads) {
    expect(new URL(read).pathname).toContain(`/tasks/${taskId}/activity`);
  }
}

test.describe('processos: histórico da tarefa em "Minhas tarefas"', () => {
  test('lê o histórico só ao abrir e mostra quem assumiu e a abertura, do mais recente ao mais antigo', async ({
    page,
    board,
    runs,
  }) => {
    seedBinding({
      board,
      binding: { triggerColumnId: 'todo', processId: MAIN_PROCESS_ID },
    });
    runs.startOnCard({ cardId: CARD_ID, bindingKey: MAIN_PROCESS_ID });
    const taskId = runs.taskIdOf({ cardId: CARD_ID, stepName: STEP_NAME });
    runs.claimAs({ taskId, personId: E2E_PERSON.personId });
    const historyReads: string[] = [];
    page.on('request', (request) => {
      if (
        new URL(request.url()).pathname.endsWith(`/tasks/${taskId}/activity`)
      ) {
        historyReads.push(request.url());
      }
    });

    await page.goto('/processos/tarefas');
    const row = page
      .getByRole('table', { name: 'Minhas tarefas' })
      .getByRole('row')
      .filter({ hasText: STEP_NAME });
    await expect(row).toBeVisible();
    expect(historyReads).toHaveLength(0);

    await row.getByText('Histórico', { exact: true }).click();

    await expect(row.getByRole('listitem')).toHaveText([
      /^Tarefa assumida por Você,/,
      /^Tarefa aberta por Sistema,/,
    ]);
    expectReadsOnlyOf({ reads: historyReads, taskId });
  });

  test('diz para quantos candidatos a tarefa ficou em cada reatribuição', async ({
    page,
    board,
    runs,
  }) => {
    seedBinding({
      board,
      binding: { triggerColumnId: 'todo', processId: MAIN_PROCESS_ID },
    });
    runs.startOnCard({ cardId: CARD_ID, bindingKey: MAIN_PROCESS_ID });
    const taskId = runs.taskIdOf({ cardId: CARD_ID, stepName: STEP_NAME });
    const { world } = runs;
    assignCandidates({
      world,
      taskId,
      candidates: [
        { kind: 'person', id: E2E_PERSON.personId },
        { kind: 'group', id: 'group-tax' },
      ],
    });
    assignCandidates({
      world,
      taskId,
      candidates: [{ kind: 'anyone', id: null }],
    });

    await page.goto('/processos/tarefas');
    const row = page
      .getByRole('table', { name: 'Minhas tarefas' })
      .getByRole('row')
      .filter({ hasText: STEP_NAME });
    await row.getByText('Histórico', { exact: true }).click();

    await expect(row.getByRole('listitem')).toHaveText([
      /^Responsável definido: qualquer membro por Você,/,
      /^Responsável definido: 2 candidatos por Você,/,
      /^Tarefa aberta por Sistema,/,
    ]);
  });
});
