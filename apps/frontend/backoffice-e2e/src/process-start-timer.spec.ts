import { expect } from '@playwright/test';

import { cardTitles, openBoard } from './support/board-screen';
import { openSimulation, savedBlock } from './support/process-assembly-screen';
import { unpublishedInitialProcess } from './support/process-documents';
import { canvas, issueStatus } from './support/process-editor-screen';
import { startedByChoice } from './support/process-event-simulation';
import type { SimulationRequest } from './support/process-service/records';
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

const START = 'Todo dia';
const CARD = 'Todo dia, 10/01/2099 08:00';

test.describe('processos: Início por tempo', () => {
  test('o processo que começa todo dia é montado, simulado, publicado, vinculado e acompanhado', async ({
    page,
    processes,
    runs,
  }) => {
    const requests: SimulationRequest[] = [];
    processes.seed(unpublishedInitialProcess());
    processes.answerSimulation((request) => {
      requests.push(request);
      return startedByChoice(request);
    });

    const panel = await chooseStartTrigger({
      page,
      trigger: 'Tempo',
      title: START,
    });
    await panel.getByLabel('Começar numa data e horário').check();
    await panel.getByLabel('Primeira vez').fill('2099-01-10T08:00');
    await panel
      .getByLabel('Unidade de intervalo')
      .selectOption({ label: 'dias' });
    await panel.getByLabel('Intervalo', { exact: true }).fill('1');
    await panel.getByLabel('Fuso horário').selectOption('America/Sao_Paulo');
    await expect(
      canvas(page).getByText(
        'Começa a cada 1 dia, a partir de 10/01/2099 às 08:00 (America/Sao_Paulo)',
      ),
    ).toBeVisible();
    await expect(issueStatus(page)).toHaveText('Sem problemas');
    await saveDraft(page);
    const start = savedBlock(processes, START);
    expect(start.data.eventDefinitions).toMatchObject([
      {
        type: 'timer',
        timeCycle: 'R/2099-01-10T08:00/P1D',
        timeZone: 'America/Sao_Paulo',
      },
    ]);

    const simulation = await openSimulation(page);
    await expect(simulation.getByLabel('Por onde começar')).toContainText(
      `${START}: Tempo`,
    );
    await simulation
      .getByRole('button', { name: 'Começar a simulação' })
      .click();
    await expect(
      simulation.getByRole('list', { name: 'Trilha' }),
    ).toContainText(`Processo iniciado pelo tempo, no Início "${START}".`);
    expect(requests.at(-1)?.start).toMatchObject({ nodeId: start.id });
    await simulation
      .getByRole('button', { name: 'Fechar', exact: true })
      .click();

    await publish(page, 1);
    runs.starts.report({
      bindingKey: EXAMPLE_BINDING_KEY,
      startName: START,
      nextAt: '2099-01-10T11:00:00Z',
    });

    const binding = await linkExampleByEvent(page);
    await expect(binding).toContainText(
      `Começa sozinho por ${START} (Tempo), e o cartão nasce em ${BIRTH_LANE}.`,
    );
    await expect(binding).toContainText(
      `${START}: próxima vez prevista em 10/01/2099 às 08:00 (America/Sao_Paulo).`,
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
    await expect(page.getByRole('main')).toContainText(
      `pelo tempo, no Início "${START}"`,
    );
    const timeline = await openRunTimeline(page);
    await expect(timeline).toContainText('Processo iniciado por um evento');
    await expect(timeline).toContainText(
      `Começou pelo tempo, no Início "${START}"`,
    );
  });

  test('uma data só começa o processo uma vez, e o vínculo mostra quando', async ({
    page,
    processes,
    runs,
  }) => {
    processes.seed(unpublishedInitialProcess());
    const panel = await chooseStartTrigger({
      page,
      trigger: 'Tempo',
      title: START,
    });

    await panel
      .getByLabel('Quando começa')
      .selectOption({ label: 'Uma vez, numa data e horário' });
    await panel
      .getByLabel('Data e horário', { exact: true })
      .fill('2099-01-31T18:00');
    await panel.getByLabel('Fuso horário').selectOption('America/Sao_Paulo');
    await saveDraft(page);

    expect(savedBlock(processes, START).data.eventDefinitions).toMatchObject([
      {
        type: 'timer',
        timeDate: '2099-01-31T18:00',
        timeZone: 'America/Sao_Paulo',
      },
    ]);
    await publish(page, 1);
    runs.starts.report({
      bindingKey: EXAMPLE_BINDING_KEY,
      startName: START,
      nextAt: '2099-01-31T21:00:00Z',
    });
    await expect(await linkExampleByEvent(page)).toContainText(
      `${START}: próxima vez prevista em 31/01/2099 às 18:00 (America/Sao_Paulo).`,
    );
  });
});
