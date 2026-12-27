import { expect } from '@playwright/test';

import { openBoard } from './support/board-screen';
import { openCardProcess } from './support/card-process-screen';
import { seedActivityRun, startActivityRun } from './support/process-activity';
import { savedBlock } from './support/process-assembly-screen';
import { MAIN_PROCESS_ID } from './support/process-documents';
import {
  openBlock,
  openEditor,
  properties,
  selectNode,
  toolbar,
} from './support/process-editor-screen';
import {
  EVENT_STEP,
  openStepSimulation,
  processWithEvents,
  withStepKind,
} from './support/process-events';
import { dialog, publish, saveDraft } from './support/process-workspace-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const CODE = 'ATRASO';
const THROW_BLOCK = 'Avisar o atraso';
const DECLARATIONS = {
  escalations: [{ id: 'x-atraso', name: 'Atraso', escalationCode: CODE }],
};

test.describe('processos: escalações no editor', () => {
  test('a escalação criada nas definições é lançada pelo fim e capturada sem interromper', async ({
    page,
    processes,
  }) => {
    processes.seed(
      withStepKind({ seed: processWithEvents({}), kind: 'automated-task' }),
    );
    await openEditor(page);
    await page.getByRole('button', { name: /^Definições/ }).click();
    const window = dialog(page, 'Definições do processo');
    await window.getByRole('tab', { name: 'Escalações' }).click();
    await window.getByRole('button', { name: 'Nova escalação' }).click();
    await window.getByLabel('Nome', { exact: true }).fill('Atraso');
    await window.getByLabel('Código', { exact: true }).fill(CODE);
    await window.getByRole('button', { name: 'Fechar' }).click();

    await selectNode(page, 'Fim');
    await properties(page)
      .getByRole('button', { name: 'Adicionar escalação' })
      .click();
    await properties(page)
      .getByRole('combobox', { name: 'Escalação 1' })
      .selectOption({ label: `Atraso (${CODE})` });
    await selectNode(page, EVENT_STEP.name);
    await properties(page)
      .getByRole('button', { name: 'Adicionar evento de borda' })
      .click();
    await properties(page)
      .getByRole('button', { name: 'Adicionar escalação' })
      .click();
    await properties(page)
      .getByRole('combobox', { name: 'Escalação 1' })
      .selectOption({ label: `Atraso (${CODE})` });
    await expect(
      properties(page).getByRole('checkbox', {
        name: /^Interrompe a atividade/,
      }),
    ).not.toBeChecked();
    await saveDraft(page);

    await expect
      .poll(() => {
        const draft = processes.draftText(MAIN_PROCESS_ID);
        return draft.split('"escalationRef"').length - 1;
      })
      .toBe(2);
    expect(processes.draftText(MAIN_PROCESS_ID)).toContain(
      '"interrupting":false',
    );
    await publish(page, 1);
    await expect
      .poll(() => processes.versionNumbers(MAIN_PROCESS_ID))
      .toEqual([1]);
  });

  test('o Lançar evento lança a escalação escolhida no meio do fluxo', async ({
    page,
    processes,
  }) => {
    processes.seed(
      processWithEvents(DECLARATIONS, [
        {
          id: 'throw',
          type: 'throw-event',
          position: { x: 320, y: 200 },
          data: { label: THROW_BLOCK },
        },
      ]),
    );
    const panel = await openBlock({ page, label: THROW_BLOCK });
    await panel.getByRole('button', { name: 'Adicionar escalação' }).click();
    await panel
      .getByRole('combobox', { name: 'Escalação 1' })
      .selectOption({ label: `Atraso (${CODE})` });
    await saveDraft(page);

    expect(savedBlock(processes, THROW_BLOCK).data).toMatchObject({
      eventDefinitions: [{ type: 'escalation', escalationRef: 'x-atraso' }],
    });
  });

  test('a simulação informa a escalação do processo chamado', async ({
    page,
    processes,
  }) => {
    processes.seed(processWithEvents(DECLARATIONS));
    processes.answerSimulation(
      openStepSimulation({
        kind: 'subprocess',
        answered: [
          {
            ...EVENT_STEP,
            type: 'escalation-thrown',
            escalationCode: CODE,
            escalationName: 'Atraso',
            origin: 'child',
          },
        ],
      }),
    );
    await openEditor(page);

    await toolbar(page).getByRole('button', { name: 'Simular' }).click();
    const simulation = page.getByRole('dialog', { name: 'Simular o processo' });
    await simulation.getByText('Escalação do processo chamado').click();
    await simulation.getByLabel('Código da escalação').fill(CODE);
    await simulation
      .getByRole('button', { name: 'Informar escalação' })
      .click();

    await expect(
      simulation.getByRole('list', { name: 'Trilha' }),
    ).toContainText(
      `${EVENT_STEP.name}: escalação Atraso (${CODE}) lançada pelo subprocesso chamado.`,
    );
  });
});

test.describe('processos: escalações na execução', () => {
  test.beforeEach(({ board, processes, runs }) => {
    seedActivityRun({ board, processes, runs });
  });

  test('a linha do tempo do cartão diz a escalação lançada e a sem captura', async ({
    page,
    runs,
  }) => {
    const { runId } = startActivityRun({ runs });
    const run = runs.world.run(runId);
    const body = {
      runId,
      step: 'register',
      stepName: 'Registrar',
      escalationCode: CODE,
      escalationName: 'Atraso',
      origin: 'event',
    };
    runs.world.record({ run, type: 'run.escalation-thrown.v1', body });
    runs.world.record({ run, type: 'run.escalation-unresolved.v1', body });
    await openBoard(page);
    const section = await openCardProcess({ page, cardTitle: 'Item 4' });
    await section.getByText('Linha do tempo', { exact: true }).click();

    await expect(section).toContainText(
      `Escalação "Atraso" (código ${CODE}) lançada na etapa "Registrar" pelo evento de lançamento`,
    );
    await expect(section).toContainText(
      `Escalação "Atraso" (código ${CODE}) sem captura na etapa "Registrar": o caminho seguiu`,
    );
  });
});
