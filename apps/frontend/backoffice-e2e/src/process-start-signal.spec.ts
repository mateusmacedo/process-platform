import { expect } from '@playwright/test';

import { cardTitles, openBoard } from './support/board-screen';
import { openSimulation, savedBlock } from './support/process-assembly-screen';
import { issueStatus } from './support/process-editor-screen';
import { startedByChoice } from './support/process-event-simulation';
import { processWithEvents } from './support/process-events';
import {
  BIRTH_LANE,
  chooseStartTrigger,
  EXAMPLE_BINDING_KEY,
  linkExampleByEvent,
} from './support/process-start-screen';
import { publish, saveDraft } from './support/process-workspace-screen';
import { openRun, openRunTimeline } from './support/run-boundaries-screen';
import { expectCurrentStep } from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const SIGNAL = 'pedido-pago';
const START = 'Pedido pago';
const CARD = 'Pedido 7 pago';
const STARTED_BY = `pelo sinal ${SIGNAL}, no Início "${START}"`;
const DECLARATIONS = { signals: [{ id: 's-pago', name: SIGNAL }] };

test.describe('processos: Início por sinal', () => {
  test('o processo que um sinal começa é montado, simulado, publicado, vinculado e acompanhado', async ({
    page,
    processes,
    runs,
  }) => {
    processes.seed(processWithEvents(DECLARATIONS));
    processes.answerSimulation(startedByChoice);

    const panel = await chooseStartTrigger({
      page,
      trigger: 'Sinal',
      title: START,
    });
    await panel
      .getByRole('combobox', { name: 'Sinal 1', exact: true })
      .selectOption({ label: SIGNAL });
    await expect(issueStatus(page)).toHaveText('Sem problemas');
    await saveDraft(page);
    expect(savedBlock(processes, START).data).toMatchObject({
      eventDefinitions: [{ type: 'signal', signalRef: 's-pago' }],
    });

    const simulation = await openSimulation(page);
    await simulation
      .getByRole('button', { name: 'Começar a simulação' })
      .click();
    await expect(
      simulation.getByRole('list', { name: 'Trilha' }),
    ).toContainText(`Processo iniciado ${STARTED_BY}.`);
    await simulation
      .getByRole('button', { name: 'Fechar', exact: true })
      .click();

    await publish(page, 1);

    await expect(await linkExampleByEvent(page)).toContainText(
      `Começa sozinho por ${START} (Sinal ${SIGNAL}), e o cartão nasce em ${BIRTH_LANE}.`,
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
