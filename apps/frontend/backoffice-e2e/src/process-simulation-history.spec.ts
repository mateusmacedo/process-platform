import { expect, type Page } from '@playwright/test';

import { OTHER_PERSON } from './support/board-service/baseline';
import { MAIN_PROCESS_ID } from './support/process-documents';
import {
  canvas,
  draftStatus,
  openEditor,
} from './support/process-editor-screen';
import { singleStepSimulation } from './support/process-service/simulation-answers';
import type { ProcessWorld } from './support/process-service/world';
import { dialog, saveDraft } from './support/process-workspace-screen';
import { memberSession, test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const SET_NAME = 'Compra pequena de teste';
const FIRST_STEP = 'Primeira etapa';
const EMPTY_SETS = 'Nenhum conjunto guardado';
const HISTORY = 'Histórico do rascunho';
const TYPED_NAME = 'Rascunho descartado';
const SAMPLE_SETS_ROUTE = /\/sample-sets(\?|$)/;
const DRAFT_ROUTE = /\/draft$/;

function editorToolbar(page: Page) {
  return page.getByRole('toolbar', { name: 'Ações do editor' });
}

function simulationDialog(page: Page) {
  return dialog(page, 'Simular o processo');
}

function activeSteps(page: Page) {
  return simulationDialog(page).getByRole('list', { name: 'Etapas ativas' });
}

function answerOneStep(processes: ProcessWorld) {
  processes.answerSimulation(
    singleStepSimulation({ step: 'task-1', name: FIRST_STEP }),
  );
}

async function openSimulation(page: Page) {
  await editorToolbar(page).getByRole('button', { name: 'Simular' }).click();
  await expect(simulationDialog(page)).toBeVisible();
}

async function closeSimulation(page: Page) {
  await simulationDialog(page)
    .getByRole('button', { name: 'Fechar', exact: true })
    .click();
  await expect(simulationDialog(page)).toHaveCount(0);
}

async function completeFirstStep(page: Page) {
  await activeSteps(page)
    .getByRole('button', { name: 'Concluir' })
    .first()
    .click();
}

async function chooseSet(page: Page) {
  const simulation = simulationDialog(page);
  await simulation
    .getByLabel('Conjunto de exemplo')
    .selectOption({ label: SET_NAME });
  await simulation.getByRole('button', { name: 'Carregar' }).click();
}

function savedSets(processes: ProcessWorld) {
  return processes.sampleSets.list(MAIN_PROCESS_ID);
}

/** A `Idempotency-Key` de cada gravação do rascunho, na ordem em que a página mandou. */
function collectDraftKeys(page: Page): (string | undefined)[] {
  const keys: (string | undefined)[] = [];
  page.on('request', (request) => {
    const path = new URL(request.url()).pathname;
    if (request.method() === 'PUT' && DRAFT_ROUTE.test(path)) {
      keys.push(request.headers()['idempotency-key']);
    }
  });
  return keys;
}

/** Grava uma revisão com um temporizador e abre o histórico. */
async function openHistoryWithTwoRevisions(page: Page) {
  await openEditor(page);
  await page.getByRole('button', { name: 'Inserir Temporizador' }).click();
  await saveDraft(page);
  await editorToolbar(page).getByRole('button', { name: HISTORY }).click();
  await expect(dialog(page, HISTORY)).toBeVisible();
}

async function restoreFirstRevision(page: Page) {
  await dialog(page, HISTORY)
    .getByRole('button', { name: 'Voltar à revisão 1' })
    .click();
  await page
    .getByRole('button', { name: 'Voltar à revisão', exact: true })
    .click();
}

test.describe('simulação: conjuntos de exemplo', () => {
  test('guarda o caminho percorrido, carrega, atualiza e exclui', async ({
    page,
    processes,
  }) => {
    answerOneStep(processes);
    await openEditor(page);
    await openSimulation(page);
    const simulation = simulationDialog(page);
    await expect(simulation.getByText(EMPTY_SETS)).toBeVisible();
    await completeFirstStep(page);

    await expect(simulation.getByText(/Use dados fictícios/)).toBeVisible();
    await simulation
      .getByRole('button', { name: 'Guardar como exemplo' })
      .click();
    await page
      .getByRole('textbox', { name: 'Nome do conjunto' })
      .fill(SET_NAME);
    await page.getByRole('button', { name: 'Guardar', exact: true }).click();
    await expect
      .poll(() => savedSets(processes).map((set) => set.name))
      .toEqual([SET_NAME]);
    expect(savedSets(processes)[0]?.content.answers).not.toEqual([]);

    await closeSimulation(page);
    await openSimulation(page);
    await expect(
      activeSteps(page).getByRole('heading', { name: FIRST_STEP }),
    ).toBeVisible();
    await chooseSet(page);
    await expect(
      activeSteps(page).getByRole('heading', { name: FIRST_STEP }),
    ).toHaveCount(0);

    await simulation.getByRole('button', { name: 'Atualizar exemplo' }).click();
    await expect.poll(() => savedSets(processes)[0]?.revision).toBe(2);

    await simulation.getByRole('button', { name: 'Excluir' }).click();
    await page
      .getByRole('button', { name: 'Excluir conjunto', exact: true })
      .click();
    await expect(simulation.getByText(EMPTY_SETS)).toBeVisible();
    expect(savedSets(processes)).toEqual([]);
  });

  test('falha ao listar oferece tentar de novo', async ({
    page,
    processes,
  }) => {
    answerOneStep(processes);
    await page.route(SAMPLE_SETS_ROUTE, (route) =>
      route.fulfill({ status: 500, json: { error: { code: 'internal' } } }),
    );
    await openEditor(page);
    await openSimulation(page);

    await expect(
      simulationDialog(page).getByRole('button', { name: 'Tentar de novo' }),
    ).toBeVisible();
  });

  test('sem processes:update o bloco não aparece', async ({
    page,
    processes,
    signIn,
  }) => {
    answerOneStep(processes);
    processes.sampleSets.seed({
      processId: MAIN_PROCESS_ID,
      name: SET_NAME,
      answers: [],
    });
    const permissions = ['processes:read'];
    await signIn(memberSession({ person: OTHER_PERSON, permissions }));
    await openEditor(page);
    await openSimulation(page);

    await expect(activeSteps(page)).toBeVisible();
    await expect(
      simulationDialog(page).getByLabel('Conjunto de exemplo'),
    ).toHaveCount(0);
  });
});

test.describe('histórico do rascunho', () => {
  test('volta a uma revisão anterior como revisão nova', async ({
    page,
    processes,
  }) => {
    await openHistoryWithTwoRevisions(page);

    await restoreFirstRevision(page);

    const history = dialog(page, HISTORY);
    await expect(history.getByRole('status')).toHaveText(
      'Rascunho voltou à revisão 1.',
    );
    await expect(history.getByText('voltada da revisão 1')).toBeVisible();
    await expect(
      canvas(page).getByText('Temporizador', { exact: true }),
    ).toHaveCount(0);
    await expect(draftStatus(page)).toHaveText('Rascunho salvo no servidor.');
    expect(processes.draftText(MAIN_PROCESS_ID)).not.toContain('Temporizador');
  });

  test('recusa a volta quando outra pessoa gravou antes', async ({
    page,
    processes,
  }) => {
    await openHistoryWithTwoRevisions(page);
    const current = processes.find(MAIN_PROCESS_ID)?.draft.document ?? {};
    processes.writeElsewhere({
      id: MAIN_PROCESS_ID,
      document: current,
      author: 'Outra pessoa',
    });

    await restoreFirstRevision(page);

    await expect(dialog(page, HISTORY).getByText('Outra pessoa')).toBeVisible();
    expect(processes.draftText(MAIN_PROCESS_ID)).toContain('Temporizador');
  });
});

test.describe('rascunho: chave por intenção', () => {
  test('a nova tentativa repete a chave, e outra edição usa outra', async ({
    page,
    mockScenario,
  }) => {
    const keys = collectDraftKeys(page);
    await openEditor(page);
    await page.getByRole('button', { name: 'Inserir Temporizador' }).click();
    await mockScenario.start('error');
    await page.getByRole('button', { name: 'Salvar rascunho' }).click();
    await expect(draftStatus(page)).toHaveText(
      'Falha ao salvar o rascunho. A edição continua aqui.',
    );
    await mockScenario.stop();
    await page.getByRole('button', { name: 'Tentar novamente' }).click();
    await expect(draftStatus(page)).toHaveText('Rascunho salvo no servidor.');

    await page.getByRole('button', { name: 'Inserir Temporizador' }).click();
    await saveDraft(page);

    const [failed, retried, next] = keys;
    expect(failed).toBeDefined();
    expect(retried).toBe(failed);
    expect(next).toBeDefined();
    expect(next).not.toBe(failed);
  });
});

test.describe('ação abandonada', () => {
  test('relata a janela de novo processo fechada com o nome digitado', async ({
    page,
    clientEvents,
  }) => {
    await openEditor(page);
    await page.getByRole('button', { name: 'Novo processo' }).click();
    const creation = dialog(page, 'Novo processo');
    await creation.getByLabel('Nome do processo').fill(TYPED_NAME);

    await page.keyboard.press('Escape');

    await expect
      .poll(() => clientEvents.ofKind('action_abandoned'))
      .toEqual([
        expect.objectContaining({
          action: 'create_process',
          reason: 'closed',
          route: '/processos',
        }),
      ]);
    expect(JSON.stringify(clientEvents.events)).not.toContain(TYPED_NAME);
  });
});
