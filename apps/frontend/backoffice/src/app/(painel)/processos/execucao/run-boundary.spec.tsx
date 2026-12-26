import { fireEvent, screen, within } from '@testing-library/react';

import { fakeProcessApi } from '@/shared/api/process-api-fake';
import {
  fakeRun,
  fakeRunApi,
  fakeTimelineEntry,
} from '@/shared/api/run-api-fake';
import type { RunBoundary } from '@/shared/api/run-boundaries-contract';
import type { RunData, TimelineEntry } from '@/shared/api/run-contract';
import { formatMoment } from '@/shared/process/process-moment';

import { payloadOfText } from '../document-payload';
import { DOCUMENT_VERSION } from '../model/document';
import { serializeDocument } from '../model/draft';
import { block, link } from '../model/test-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { RunDiagram } from './run-diagram';
import { renderRunScreen } from './run-screen-test-kit';

mockReactFlow();

const DUE_AT = '2026-12-12T09:00:00.000Z';
const REVIEW = 'Revisar contrato';
const LATE = 'Passou de dois dias';
const DRAWING = payloadOfText(
  serializeDocument({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: {
      nodes: [
        block({ id: 'start', type: 'start', data: { label: 'Início' } }),
        block({ id: 'step-1', type: 'human-task', data: { label: REVIEW } }),
        {
          ...block({
            id: 'late',
            type: 'exception',
            data: { label: LATE, interrupting: false },
          }),
          parentId: 'step-1',
        },
        block({ id: 'end', type: 'end', data: { label: 'Fim' } }),
      ],
      edges: [
        link({ source: 'start', target: 'step-1' }),
        link({ source: 'step-1', target: 'end' }),
        link({ source: 'late', target: 'end' }),
      ],
    },
  }),
);

const ARMED: RunBoundary = {
  step: 'step-1',
  id: 'late',
  name: LATE,
  trigger: 'timer',
  interrupting: false,
  dueAt: DUE_AT,
  occurrence: 2,
  occurrences: 3,
};

function waitingRun(): RunData {
  const run = fakeRun();
  const [review] = run.activations;
  return { ...run, activations: [{ ...review, boundaries: [ARMED] }] };
}

interface RenderRunParams {
  readonly run: RunData;
  readonly timeline?: readonly TimelineEntry[];
}

function renderRun({ run, timeline = [] }: RenderRunParams) {
  const runs = fakeRunApi([run]);
  runs.setTimeline(run.runId, timeline);
  renderRunScreen({
    runs,
    processes: fakeProcessApi([
      {
        id: 'p-1',
        name: 'Compras',
        versions: [{ document: DRAWING ?? {} }],
      },
    ]),
    children: <RunDiagram runId={run.runId} />,
  });
}

async function openBlock(name: RegExp) {
  fireEvent.click(await screen.findByRole('group', { name }));
}

describe('RunDiagram: eventos de borda', () => {
  it('mostra no painel da etapa em curso o evento armado, com o vencimento e quantas ocorrências faltam', async () => {
    renderRun({ run: waitingRun() });

    await openBlock(/^Tarefa humana: Revisar contrato/);

    const section = await screen.findByRole('region', {
      name: 'Eventos de borda ativos',
    });
    expect(within(section).getByRole('listitem').textContent).toBe(
      `${LATE}Dispara pelo tempo; a atividade continua.Vence em ${formatMoment(DUE_AT)} (ocorrência 2 de 3, falta 1 depois desta)`,
    );
  });

  it('mostra o disparo na linha do tempo e no painel do evento de borda', async () => {
    const triggered = fakeTimelineEntry({
      type: 'run.boundary-triggered.v1',
      body: {
        step: 'step-1',
        stepName: REVIEW,
        exception: 'late',
        exceptionName: LATE,
        trigger: 'timer',
        interrupting: false,
        dueAt: DUE_AT,
        firedAt: DUE_AT,
        cancelledItems: 0,
        occurrence: 1,
      },
    });
    renderRun({ run: waitingRun(), timeline: [triggered] });

    await openBlock(/^Evento de borda: Passou de dois dias/);

    const panel = await screen.findByRole('complementary', { name: LATE });
    expect(
      within(panel).getByText(`Evento de borda disparado: ${LATE}`),
    ).toBeTruthy();
    expect(
      within(panel).getByText(
        `Disparou pelo tempo, previsto para ${formatMoment(DUE_AT)}, ocorrência 1.`,
      ),
    ).toBeTruthy();
    expect(
      screen.getByText(
        `Borda "${LATE}" disparada pelo tempo na etapa "${REVIEW}", sem interromper a atividade (previsto para ${formatMoment(DUE_AT)}, ocorrência 1)`,
      ),
    ).toBeTruthy();
  });

  it('diz no painel da etapa e na linha do tempo que uma pessoa acionou o evento de borda', async () => {
    const raised = fakeTimelineEntry({
      type: 'run.step-decided.v1',
      body: { step: 'step-1', stepName: REVIEW, exits: ['late'] },
    });
    renderRun({ run: fakeRun({ activations: [] }), timeline: [raised] });

    await openBlock(/^Tarefa humana: Revisar contrato/);

    expect(
      await screen.findByText(`Evento de borda acionado: ${LATE}`),
    ).toBeTruthy();
    expect(
      screen.getByText(
        `Borda "${LATE}" acionada por uma pessoa na etapa "${REVIEW}", interrompendo a atividade`,
      ),
    ).toBeTruthy();
  });
});
