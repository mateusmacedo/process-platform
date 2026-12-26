import { expect, type Page } from '@playwright/test';

import {
  insertBlock,
  openLinkedPicker,
  openSimulation,
  savedBlock,
  savedTargets,
} from './support/process-assembly-screen';
import {
  issueStatus,
  openEditor,
  properties,
} from './support/process-editor-screen';
import {
  ANSWER_DECLARATIONS,
  ANSWER_MESSAGE,
  ANSWER_STEP,
  DEADLINE_STEP,
  EXPIRED_END,
  eventGatewayProcess,
  FIRST_STEP,
  RACE,
  SAMPLE_WAITS,
  startRace,
} from './support/process-event-gateway';
import { raceWonByDeadline } from './support/process-event-simulation';
import { processWithEvents } from './support/process-events';
import { publish, saveDraft } from './support/process-workspace-screen';
import { returnToTab } from './support/return-to-tab';
import { openRun, openRunTimeline } from './support/run-boundaries-screen';
import { expectCurrentStep, runDiagram } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

async function insertAnswerWait(page: Page): Promise<void> {
  const panel = await insertBlock({
    page,
    from: FIRST_STEP,
    to: 'Fim',
    kind: /^Aguardar evento/,
    title: ANSWER_STEP,
  });
  await panel.getByRole('button', { name: 'Adicionar mensagem' }).click();
  await panel
    .getByRole('combobox', { name: 'Mensagem 1', exact: true })
    .selectOption({ label: ANSWER_MESSAGE });
}

/** O prazo sai da própria Decisão, cujo seletor só oferece quem espera um evento. */
async function addDeadline(page: Page): Promise<void> {
  const picker = await openLinkedPicker({ page, output: `Saída de ${RACE}` });
  await expect(
    picker.getByRole('button', { name: /^Aguardar evento/ }),
  ).toBeVisible();
  await expect(
    picker.getByRole('button', { name: /^Tarefa humana/ }),
  ).toHaveCount(0);
  await picker.getByRole('button', { name: /^Temporizador/ }).click();
  await expect(picker).toBeHidden();
  const panel = properties(page);
  await panel.getByLabel('Título', { exact: true }).fill(DEADLINE_STEP);
  await panel.getByLabel('Unidade de duração').selectOption({ label: 'dias' });
  await panel.getByLabel('Duração', { exact: true }).fill('2');
}

async function endAfterDeadline(page: Page): Promise<void> {
  const picker = await openLinkedPicker({
    page,
    output: `Saída de ${DEADLINE_STEP}`,
  });
  await picker.getByRole('button', { name: /^Fim Encerra o caminho/ }).click();
  await expect(picker).toBeHidden();
  const panel = properties(page);
  await panel.getByLabel('Título', { exact: true }).fill(EXPIRED_END);
  await panel
    .getByLabel('Desfecho', { exact: true })
    .selectOption({ label: 'Expirado' });
}

/** Monta, no editor já aberto, a Decisão entre a resposta e o prazo de dois dias, e salva o rascunho. */
async function buildRace(page: Page): Promise<void> {
  await insertAnswerWait(page);
  await insertBlock({
    page,
    from: FIRST_STEP,
    to: ANSWER_STEP,
    kind: /^Decisão por evento/,
    title: RACE,
  });
  await addDeadline(page);
  await endAfterDeadline(page);
  await saveDraft(page);
}

test.describe('processos: Decisão por evento', () => {
  test('a decisão entre a resposta e o prazo é montada, simulada, publicada e segue pela resposta que chega', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    test.slow();
    processes.seed(processWithEvents(ANSWER_DECLARATIONS));
    processes.answerSimulation(raceWonByDeadline);
    await openEditor(page);
    await buildRace(page);
    await expect(issueStatus(page)).toHaveText('Sem problemas');
    expect(savedBlock(processes, RACE).type).toBe('event-gateway');
    expect(savedTargets(processes, RACE)).toEqual([DEADLINE_STEP, ANSWER_STEP]);
    expect(savedTargets(processes, DEADLINE_STEP)).toEqual([EXPIRED_END]);

    const simulation = await openSimulation(page);
    await simulation.getByRole('button', { name: 'Concluir' }).first().click();
    await simulation.getByRole('button', { name: 'Prazo vencido' }).click();
    const trail = simulation.getByRole('list', { name: 'Trilha' });
    await expect(trail).toContainText(
      `${RACE}: seguiu por ${DEADLINE_STEP}, o primeiro evento a ocorrer.`,
    );
    await expect(trail).toContainText(`Saiu da espera: ${ANSWER_STEP}.`);
    await simulation
      .getByRole('button', { name: 'Fechar', exact: true })
      .click();

    await publish(page, 1);

    const runId = startRace({
      board,
      runs,
      waits: {
        answer: savedBlock(processes, ANSWER_STEP).id,
        deadline: savedBlock(processes, DEADLINE_STEP).id,
      },
    });
    await openRun(page, runId);
    await expectCurrentStep({ page, step: ANSWER_STEP });
    await expectCurrentStep({ page, step: DEADLINE_STEP });
    runs.messageElsewhere({
      runId,
      activationId: runs.activationIdOf({ runId, stepName: ANSWER_STEP }),
      messageName: ANSWER_MESSAGE,
    });
    await returnToTab(page);

    const timeline = await openRunTimeline(page);
    await expect(timeline).toContainText(
      `Decisão "${RACE}" seguiu por ${ANSWER_STEP}, o primeiro evento a ocorrer. Saiu da espera: ${DEADLINE_STEP}.`,
    );
    await expect(timeline).toContainText('Temporizador retirado');
  });

  test('o prazo que vence antes tira a resposta da espera, e o diagrama diz o que ocorreu primeiro', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    processes.seed(eventGatewayProcess());
    const runId = startRace({
      board,
      runs,
      waits: SAMPLE_WAITS,
      outcome: 'expired',
    });
    runs.elapse({
      runId,
      activationId: runs.activationIdOf({ runId, stepName: DEADLINE_STEP }),
    });

    await openRun(page, runId);

    const diagram = runDiagram(page);
    await diagram.getByRole('group', { name: /^Decisão por evento: / }).click();
    await expect(page.getByRole('complementary', { name: RACE })).toContainText(
      `Primeiro evento a ocorrer: ${DEADLINE_STEP}`,
    );
    await diagram
      .getByRole('group', { name: /^(?!Conexão).*: Resposta chegou/ })
      .click();
    await expect(
      page.getByRole('complementary', { name: ANSWER_STEP }),
    ).toContainText(`Saiu da espera: ${DEADLINE_STEP} ocorreu primeiro`);
    const timeline = await openRunTimeline(page);
    await expect(timeline).toContainText(
      `Decisão "${RACE}" seguiu por ${DEADLINE_STEP}, o primeiro evento a ocorrer. Saiu da espera: ${ANSWER_STEP}.`,
    );
    await expect(timeline).toContainText(
      'Espera da mensagem retirada: outro evento da decisão ocorreu primeiro',
    );
  });
});
