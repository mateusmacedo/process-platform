import { expect } from '@playwright/test';

import { cardTitles, openBoard } from './support/board-screen';
import { openSimulation, savedBlock } from './support/process-assembly-screen';
import { issueStatus } from './support/process-editor-screen';
import { startedByChoice } from './support/process-event-simulation';
import { processWithEvents } from './support/process-events';
import {
  MESSAGE_DECLARATIONS,
  ORDER_MESSAGE,
} from './support/process-messages';
import type {
  JsonObject,
  SimulationRequest,
  ValidationBody,
} from './support/process-service/records';
import {
  BIRTH_LANE,
  chooseStartTrigger,
  EXAMPLE_BINDING_KEY,
  linkExampleByEvent,
} from './support/process-start-screen';
import {
  publish,
  publishButton,
  saveDraft,
} from './support/process-workspace-screen';
import { openRun, openRunTimeline } from './support/run-boundaries-screen';
import { expectCurrentStep } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const START = 'Pedido chegou';
const CARD = 'Pedido 7';
const STARTED_BY = `pela mensagem ${ORDER_MESSAGE}, no Início "${START}"`;

const MISSING_MESSAGE: ValidationBody = {
  issues: [
    {
      key: 'missing-message-reference:start',
      code: 'missing-message-reference',
      severity: 'error',
      message: `${START}: escolha a mensagem que começa o processo.`,
      nodeId: 'start',
      field: 'messageRef',
    },
  ],
  levels: [],
};

/** Como o serviço: o Início por mensagem sem a mensagem é erro, e a declaração sozinha não o corrige. */
function validated(document: JsonObject): ValidationBody {
  const text = JSON.stringify(document);
  const byMessage = text.includes('"type":"message"');
  return byMessage && !text.includes('"messageRef":"m-order"')
    ? MISSING_MESSAGE
    : { issues: [], levels: [] };
}

test.describe('processos: Início por mensagem', () => {
  test('o processo que uma mensagem começa é montado, validado, simulado, publicado, vinculado e acompanhado', async ({
    page,
    processes,
    runs,
  }) => {
    const requests: SimulationRequest[] = [];
    processes.seed(processWithEvents(MESSAGE_DECLARATIONS));
    processes.answerValidation(validated);
    processes.answerSimulation((request) => {
      requests.push(request);
      return startedByChoice(request);
    });

    const panel = await chooseStartTrigger({
      page,
      trigger: 'Mensagem',
      title: START,
    });
    await expect(issueStatus(page)).toHaveText('1 problema: 1 erro');
    await expect(publishButton(page)).toBeDisabled();
    await panel
      .getByRole('combobox', { name: 'Mensagem 1', exact: true })
      .selectOption({ label: ORDER_MESSAGE });
    await panel.getByLabel('Chave dos dados capturados').fill('pedido');
    await expect(issueStatus(page)).toHaveText('Sem problemas');
    await saveDraft(page);
    const start = savedBlock(processes, START);
    expect(start.data).toMatchObject({
      eventDefinitions: [{ type: 'message', messageRef: 'm-order' }],
      eventOutputs: [{ key: 'pedido' }],
    });

    const simulation = await openSimulation(page);
    await expect(simulation.getByLabel('Por onde começar')).toContainText(
      `${START}: Mensagem ${ORDER_MESSAGE}`,
    );
    await simulation.getByLabel('Número (obrigatório)').fill('7');
    await simulation
      .getByRole('button', { name: 'Começar a simulação' })
      .click();
    await expect(
      simulation.getByRole('list', { name: 'Trilha' }),
    ).toContainText(`Processo iniciado ${STARTED_BY}.`);
    expect(requests.at(-1)?.start).toMatchObject({
      nodeId: start.id,
      values: { numero: 7 },
    });
    await simulation
      .getByRole('button', { name: 'Fechar', exact: true })
      .click();

    await publish(page, 1);

    await expect(await linkExampleByEvent(page)).toContainText(
      `Começa sozinho por ${START} (Mensagem ${ORDER_MESSAGE}), e o cartão nasce em ${BIRTH_LANE}.`,
    );

    const { runId } = runs.starts.occur({
      bindingKey: EXAMPLE_BINDING_KEY,
      startName: START,
      cardTitle: CARD,
    });
    await openBoard(page);
    await expect(cardTitles(page, BIRTH_LANE)).toContainText([CARD]);
    await openRun(page, runId);
    await expectCurrentStep({ page, step: 'Primeira etapa' });
    await expect(page.getByRole('main')).toContainText(STARTED_BY);
    await expect(await openRunTimeline(page)).toContainText(
      `Começou ${STARTED_BY}`,
    );
  });
});
