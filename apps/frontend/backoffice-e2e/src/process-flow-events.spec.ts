import { expect, type Locator, type Page } from '@playwright/test';

import { savedCard } from './support/board-setup';
import {
  buildDelivery,
  DELIVERED_END,
  savedDelivery,
  startDelivery,
} from './support/process-delivery-screen';
import {
  canvas,
  issueStatus,
  openBlock,
  openEditor,
  properties,
  toolbar,
} from './support/process-editor-screen';
import { processWithEvents } from './support/process-events';
import {
  FLOW_EVENTS_CARD_ID,
  MILESTONE,
  PAYMENT_DECLARATIONS,
  PAYMENT_MESSAGE,
  PAYMENT_STEP,
  TIMER_STEP,
} from './support/process-flow-events';
import {
  timedTermination,
  UNCALCULATED_TIME,
  uncalculatedTime,
} from './support/process-flow-simulation';
import {
  dialog,
  publish,
  publishButton,
} from './support/process-workspace-screen';
import { returnToTab } from './support/return-to-tab';
import { openRun, openRunTimeline } from './support/run-boundaries-screen';
import {
  expectCurrentStep,
  openCurrentStep,
} from './support/run-diagram-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const DUE_AT = '2030-01-10T12:00:00Z';

/** Abre a simulação do processo que está no editor. */
async function simulate(page: Page): Promise<Locator> {
  await toolbar(page).getByRole('button', { name: 'Simular' }).click();
  return dialog(page, 'Simular o processo');
}

test.describe('processos: eventos do fluxo e fins', () => {
  test('o processo com marco, tempo, mensagem e término é montado, simulado, publicado e acompanhado', async ({
    page,
    board,
    processes,
    runs,
  }) => {
    processes.seed(processWithEvents(PAYMENT_DECLARATIONS));
    processes.answerSimulation(timedTermination);
    await openEditor(page);
    await buildDelivery(page);
    await expect(issueStatus(page)).toHaveText('Sem problemas');

    const simulation = await simulate(page);
    await expect(simulation).toContainText('Espera 2 dias.');
    await simulation.getByRole('button', { name: 'Fechar' }).click();
    await expect(simulation).toBeHidden();

    await publish(page, 1);

    const runId = startDelivery({
      board,
      runs,
      blocks: savedDelivery(processes),
      dueAt: DUE_AT,
    });
    expect(savedCard({ board, cardId: FLOW_EVENTS_CARD_ID })?.columnId).toBe(
      'done',
    );
    await openRun(page, runId);
    const waiting = await openCurrentStep({ page, step: TIMER_STEP });
    await expect(
      waiting.getByRole('region', { name: 'Temporizador' }),
    ).toContainText('Vence em');

    runs.elapse({
      runId,
      activationId: runs.activationIdOf({ runId, stepName: TIMER_STEP }),
    });
    await returnToTab(page);
    await expectCurrentStep({ page, step: PAYMENT_STEP });
    runs.messageElsewhere({
      runId,
      activationId: runs.activationIdOf({ runId, stepName: PAYMENT_STEP }),
      messageName: PAYMENT_MESSAGE,
    });
    await returnToTab(page);

    const timeline = await openRunTimeline(page);
    await expect(timeline).toContainText('Encerrada por término: Concluído');
    await expect(timeline).toContainText(
      `O tempo da etapa "${TIMER_STEP}" venceu`,
    );
    await expect(timeline).toContainText(
      `${DELIVERED_END}: término, encerrou tudo no processo. Nada mais estava aberto.`,
    );
    await expect(timeline).toContainText(
      `Processo encerrado pelo Fim com término "${DELIVERED_END}": Concluído`,
    );
  });

  test('o canvas resume cada evento, e o rascunho guarda a definição de cada um', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithEvents(PAYMENT_DECLARATIONS));
    await openEditor(page);

    await buildDelivery(page);

    await expect(canvas(page).getByText(`Marco: ${MILESTONE}`)).toBeVisible();
    await expect(canvas(page).getByText('Espera 2 dias')).toBeVisible();
    await expect(canvas(page).getByText('Encerra tudo')).toBeVisible();
    const { milestone, timer, payment, end } = savedDelivery(processes);
    expect(milestone.data).toMatchObject({ milestone: MILESTONE });
    expect(timer.data).toMatchObject({
      eventDefinitions: [{ type: 'timer', timeDuration: 'P2D' }],
    });
    expect(payment.data).toMatchObject({
      eventDefinitions: [{ type: 'message', messageRef: 'm-payment' }],
    });
    expect(end.data).toMatchObject({
      outcome: 'completed',
      eventDefinitions: [{ type: 'terminate' }],
    });
  });
});

test.describe('processos: problemas dos eventos do fluxo e dos fins', () => {
  test('sem nenhum Fim, o problema do processo aparece na lista e impede a publicação', async ({
    page,
    processes,
  }) => {
    const problem = 'O processo não tem um bloco Fim.';
    const missingEnd = {
      key: 'missing-end',
      code: 'missing-end',
      severity: 'error' as const,
      message: problem,
    };
    processes.answerValidation((document) => ({
      issues: JSON.stringify(document).includes('"type":"end"')
        ? []
        : [missingEnd],
      levels: [],
    }));
    await openBlock({ page, label: 'Fim' });
    await expect(issueStatus(page)).toHaveText('Sem problemas');

    await toolbar(page).getByRole('button', { name: 'Excluir' }).click();

    await expect(canvas(page).getByText('Fim', { exact: true })).toHaveCount(0);
    await expect(properties(page)).toContainText(problem);
    await expect(publishButton(page)).toBeDisabled();
    await expect(publishButton(page)).toHaveAccessibleDescription(
      'Corrija o erro do processo para publicar.',
    );
  });

  test('a espera sem evento mostra o problema no lugar de escolher o evento', async ({
    page,
    processes,
  }) => {
    const label = 'Esperar a resposta';
    const problem = `${label}: escolha o evento que o bloco espera.`;
    processes.seed(
      processWithEvents(PAYMENT_DECLARATIONS, [
        {
          id: 'wait',
          type: 'wait-event',
          position: { x: 320, y: 120 },
          data: { label },
        },
      ]),
    );
    processes.answerValidation(() => ({
      issues: [
        {
          key: 'missing-event-definition:wait',
          code: 'missing-event-definition',
          severity: 'error',
          message: problem,
          nodeId: 'wait',
          field: 'eventDefinitions',
        },
      ],
      levels: [],
    }));

    const panel = await openBlock({ page, label });

    await expect(panel).toContainText(problem);
    await expect(
      panel.getByRole('button', { name: 'Adicionar tempo' }),
    ).toBeVisible();
    await expect(publishButton(page)).toBeDisabled();
  });
});

test.describe('processos: tempo e término na simulação', () => {
  test('vencer o tempo leva ao Fim com término, e a trilha diz o que ele encerrou', async ({
    page,
    processes,
  }) => {
    processes.answerSimulation(timedTermination);
    await openEditor(page);
    const simulation = await simulate(page);

    await simulation.getByRole('button', { name: 'Prazo vencido' }).click();

    const trail = simulation.getByRole('list', { name: 'Trilha' });
    await expect(trail).toContainText(
      'Pedido recusado: término, encerrou tudo no processo.',
    );
    await expect(trail).toContainText('2 etapas abertas foram encerradas.');
    await expect(trail).toContainText(
      '1 atividade automática em curso foi cancelada, e o efeito dela pode ter ocorrido.',
    );
  });

  test('o tempo que não se calcula fica com uma pessoa, e a tela explica', async ({
    page,
    processes,
  }) => {
    processes.answerSimulation(uncalculatedTime);
    await openEditor(page);

    const simulation = await simulate(page);

    await expect(simulation).toContainText(
      'Não deu para calcular o tempo desta espera, e a etapa ficou com uma pessoa.',
    );
    await expect(simulation).toContainText(UNCALCULATED_TIME);
    await expect(
      simulation.getByRole('button', { name: 'Prazo vencido' }),
    ).toHaveCount(0);
  });
});
