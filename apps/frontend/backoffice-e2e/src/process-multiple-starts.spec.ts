import { expect } from '@playwright/test';

import { dragBetween } from './flow-drag';
import {
  insertBlock,
  makeRoom,
  openLinkedPicker,
  openSimulation,
  savedBlock,
  savedTargets,
} from './support/process-assembly-screen';
import { unpublishedInitialProcess } from './support/process-documents';
import {
  edge,
  issueStatus,
  openEditor,
  port,
  properties,
} from './support/process-editor-screen';
import { startedByChoice } from './support/process-event-simulation';
import type {
  JsonObject,
  SimulationRequest,
  ValidationBody,
} from './support/process-service/records';
import { publish, saveDraft } from './support/process-workspace-screen';
import { test } from './support/session-test';

test.use({ viewport: { width: 1600, height: 1000 } });

const FIRST_STEP = 'Primeira etapa';
const SECOND_STEP = 'Reservar o estoque';
const SITE_START = 'Site';
/** A Convergência que reúne os dois Inícios: a etapa aceita uma entrada só. */
const GATHERING = 'Pedido recebido';

interface DrawnBlock {
  readonly id: string;
  readonly type: string;
  readonly data: { readonly label: string };
}

/** Como o serviço: mais de um Início sem gatilho é aviso em cada um deles, e a versão ainda pode ser publicada. */
function validated(document: JsonObject): ValidationBody {
  const { nodes } = document.graph as { readonly nodes: readonly DrawnBlock[] };
  const starts = nodes.filter(({ type }) => type === 'start');
  if (starts.length < 2) {
    return { issues: [], levels: [] };
  }
  return {
    issues: starts.map(({ id, data }) => ({
      key: `multiple-starts:${id}`,
      code: 'multiple-starts',
      severity: 'warning',
      message: `${data.label}: o processo tem mais de um Início, e cada execução começa por um só.`,
      nodeId: id,
    })),
    levels: [],
  };
}

test.describe('processos: mais de um Início', () => {
  test('o segundo Início se reúne ao primeiro antes da mesma etapa, é simulado e publicado', async ({
    page,
    processes,
  }) => {
    const requests: SimulationRequest[] = [];
    processes.seed(unpublishedInitialProcess());
    processes.answerValidation(validated);
    processes.answerSimulation((request) => {
      requests.push(request);
      return startedByChoice(request);
    });
    await openEditor(page);
    const title = properties(page).getByLabel('Título', { exact: true });

    await insertBlock({
      page,
      from: 'Início',
      to: FIRST_STEP,
      kind: /^Convergência de alternativas/,
      title: GATHERING,
    });
    await page
      .getByRole('button', { name: 'Inserir Início', exact: true })
      .click();
    await title.fill(SITE_START);
    await makeRoom(page);
    await dragBetween({
      page,
      from: port(page, `Saída de ${SITE_START}`),
      to: port(page, `Entrada de ${GATHERING}`),
    });
    await expect(
      edge(page, `Conexão de ${SITE_START} para ${GATHERING}`),
    ).toHaveCount(1);
    await expect(issueStatus(page)).toHaveText('2 problemas: 2 avisos');
    await saveDraft(page);
    expect(savedTargets(processes, SITE_START)).toEqual([GATHERING]);
    expect(savedTargets(processes, 'Início')).toEqual([GATHERING]);
    expect(savedTargets(processes, GATHERING)).toEqual([FIRST_STEP]);

    const simulation = await openSimulation(page);
    await simulation
      .getByLabel('Por onde começar')
      .selectOption({ label: `${SITE_START}: sem gatilho` });
    await simulation
      .getByRole('button', { name: 'Começar a simulação' })
      .click();
    await expect(
      simulation.getByRole('list', { name: 'Trilha' }),
    ).toContainText(`Processo iniciado no Início "${SITE_START}".`);
    expect(requests.at(-1)?.start).toMatchObject({
      nodeId: savedBlock(processes, SITE_START).id,
    });
    await simulation
      .getByRole('button', { name: 'Fechar', exact: true })
      .click();

    await publish(page, 1);
  });

  test('o Início leva a duas etapas ao mesmo tempo, e o rascunho guarda as duas saídas', async ({
    page,
    processes,
  }) => {
    processes.seed(unpublishedInitialProcess());
    await openEditor(page);

    const picker = await openLinkedPicker({ page, output: 'Saída de Início' });
    await picker.getByRole('button', { name: /^Tarefa humana/ }).click();
    await properties(page)
      .getByLabel('Título', { exact: true })
      .fill(SECOND_STEP);

    await expect(
      edge(page, `Conexão de Início para ${SECOND_STEP}`),
    ).toHaveCount(1);
    await saveDraft(page);
    expect(savedTargets(processes, 'Início')).toEqual([
      FIRST_STEP,
      SECOND_STEP,
    ]);
  });
});
