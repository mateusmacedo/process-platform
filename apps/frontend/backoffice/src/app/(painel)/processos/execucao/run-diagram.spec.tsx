import { fireEvent, screen, waitFor } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import {
  fakeRun,
  fakeRunApi,
  fakeTimelineEntry,
} from '@/shared/api/run-api-fake';

import { payloadOfText } from '../document-payload';
import { DOCUMENT_VERSION } from '../model/document';
import { serializeDocument } from '../model/draft';
import { block, decisionBranches, link } from '../model/test-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { RunDiagram } from './run-diagram';
import { renderRunScreen } from './run-screen-test-kit';

mockReactFlow();

const DRAWING = payloadOfText(
  serializeDocument({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: {
      nodes: [
        block({ id: 'start', type: 'start', data: { label: 'Início' } }),
        block({ id: 'review', type: 'task', data: { label: 'Analisar' } }),
        block({ id: 'approve', type: 'task', data: { label: 'Aprovar' } }),
        block({ id: 'end', type: 'end', data: { label: 'Fim' } }),
      ],
      edges: [
        link({ source: 'start', target: 'review' }),
        link({ source: 'review', target: 'approve' }),
        link({ source: 'approve', target: 'end' }),
      ],
    },
  }),
);

function processes() {
  return fakeProcessApi([
    {
      id: 'p-1',
      name: 'Compras',
      versions: [{ document: DRAWING ?? {} }],
    },
  ]);
}

const RUN = fakeRun({
  activations: [
    {
      activationId: 'token-2',
      taskId: 'run-1.a-2',
      step: 'approve',
      stepName: 'Aprovar',
      waiting: 'person',
      milestone: null,
    },
  ],
});

function runsWithTimeline() {
  const runs = fakeRunApi([RUN]);
  runs.setTimeline('run-1', [
    fakeTimelineEntry({
      eventId: 'e-2',
      type: 'run.step-decided.v1',
      occurredAt: '2026-12-10T10:00:00.000Z',
      body: { step: 'review', stepName: 'Analisar', exits: ['out'] },
    }),
    fakeTimelineEntry({ eventId: 'e-1', body: { trigger: 'column' } }),
  ]);
  return runs;
}

const PARALLEL_DRAWING = payloadOfText(
  serializeDocument({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: {
      nodes: [
        block({ id: 'start', type: 'start', data: { label: 'Início' } }),
        block({
          id: 'split',
          type: 'parallel-split',
          data: { label: 'Dividir', branches: decisionBranches },
        }),
        block({ id: 'pack', type: 'task', data: { label: 'Embalar' } }),
        block({ id: 'bill', type: 'task', data: { label: 'Faturar' } }),
        block({
          id: 'join',
          type: 'parallel-join',
          data: { label: 'Juntar', pairId: 'split' },
        }),
        block({ id: 'end', type: 'end', data: { label: 'Fim' } }),
      ],
      edges: [
        link({ source: 'start', target: 'split' }),
        link({ source: 'split', target: 'pack', sourceHandle: 'yes' }),
        link({ source: 'split', target: 'bill', sourceHandle: 'no' }),
        link({ source: 'pack', target: 'join' }),
        link({ source: 'bill', target: 'join' }),
        link({ source: 'join', target: 'end' }),
      ],
    },
  }),
);

/** O `run` com o estado de cada etapa: o pacote pronto esperando na junção e o faturamento em curso. */
function runsWithStepStates() {
  return fakeRunApi([
    fakeRun({
      activations: [
        {
          activationId: 'token-3',
          taskId: 'run-1.a-3',
          step: 'bill',
          stepName: 'Faturar',
          waiting: 'person',
          milestone: null,
        },
      ],
      stepStates: {
        states: new Map([
          ['start', 'done'],
          ['split', 'done'],
          ['pack', 'done'],
          ['join', 'waiting'],
          ['bill', 'active'],
        ]),
        takenExits: new Set(['start:out', 'split:yes', 'split:no', 'pack:out']),
      },
    }),
  ]);
}

describe('RunDiagram', () => {
  it('marca a etapa resolvida e a em curso sobre o desenho da versão da execução', async () => {
    renderRunScreen({
      runs: runsWithTimeline(),
      processes: processes(),
      children: <RunDiagram runId="run-1" />,
    });

    expect(
      await screen.findByRole('heading', { name: 'Compras' }),
    ).toBeTruthy();
    expect(screen.getByText('Versão 1')).toBeTruthy();
    expect(
      await screen.findByRole('group', { name: 'Etapa: Analisar, concluída' }),
    ).toBeTruthy();
    expect(
      screen.getByRole('group', { name: 'Etapa: Aprovar, etapa atual' }),
    ).toBeTruthy();
    expect(
      screen.getByText(/Última mudança: Etapa "Analisar" resolvida/),
    ).toBeTruthy();
  });

  it('marca, pelo estado de cada etapa do run, as etapas atravessadas e a espera na junção', async () => {
    renderRunScreen({
      runs: runsWithStepStates(),
      processes: fakeProcessApi([
        {
          id: 'p-1',
          name: 'Compras',
          versions: [{ document: PARALLEL_DRAWING ?? {} }],
        },
      ]),
      children: <RunDiagram runId="run-1" />,
    });

    expect(
      await screen.findByRole('group', {
        name: 'Sincronização paralela: Juntar, em espera',
      }),
    ).toBeTruthy();
    expect(
      screen.getByRole('group', { name: 'Início, concluída' }),
    ).toBeTruthy();
    expect(
      screen.getByRole('group', {
        name: 'Abertura paralela: Dividir, concluída',
      }),
    ).toBeTruthy();
    expect(
      screen.getByRole('group', { name: 'Etapa: Embalar, concluída' }),
    ).toBeTruthy();
    expect(
      screen.getByRole('group', { name: 'Etapa: Faturar, etapa atual' }),
    ).toBeTruthy();
  });

  it('oferece a impressão do diagrama da execução', async () => {
    renderRunScreen({
      runs: runsWithTimeline(),
      processes: processes(),
      children: <RunDiagram runId="run-1" />,
    });

    fireEvent.click(await screen.findByRole('button', { name: 'Imprimir' }));

    expect(
      screen.getByRole('dialog', { name: 'Imprimir o diagrama' }),
    ).toBeTruthy();
  });

  it('pausa pelo run para quem tem executions:manage e lê de novo', async () => {
    const runs = runsWithTimeline();
    renderRunScreen({
      runs,
      processes: processes(),
      children: <RunDiagram runId="run-1" />,
    });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Pausar processo' }),
    );

    expect(
      await screen.findByText(
        'Pausa pedida. A execução fica pausada quando as etapas em curso chegarem a um ponto seguro; até lá, as etapas não aceitam decisão.',
      ),
    ).toBeTruthy();
    expect(runs.interventions).toMatchObject([{ kind: 'pause' }]);
    expect(await screen.findByText('Pausa solicitada')).toBeTruthy();
  });

  it('sem executions:manage, não oferece pausar nem cancelar', async () => {
    renderRunScreen({
      runs: runsWithTimeline(),
      processes: processes(),
      permissions: ['executions:read'],
      children: <RunDiagram runId="run-1" />,
    });

    expect(
      await screen.findByRole('heading', { name: 'Compras' }),
    ).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Pausar processo' }),
    ).toBeNull();
    expect(
      screen.queryByRole('button', { name: 'Cancelar processo' }),
    ).toBeNull();
  });

  it('diz que a execução não está no espaço quando o run responde 404', async () => {
    renderRunScreen({ children: <RunDiagram runId="run-x" /> });

    expect(
      await screen.findByText(
        'Esta execução não está no espaço, ou o início dela ainda não chegou.',
      ),
    ).toBeTruthy();
  });

  it('com a leitura falhando, oferece a nova tentativa', async () => {
    const runs = runsWithTimeline();
    runs.failNext('viewRun', failed({ kind: 'server', status: 502 }));
    renderRunScreen({
      runs,
      processes: processes(),
      children: <RunDiagram runId="run-1" />,
    });

    expect(
      await screen.findByText('Não foi possível carregar a execução.'),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: /Tentar de novo/ }));

    await waitFor(() =>
      expect(screen.getByRole('heading', { name: 'Compras' })).toBeTruthy(),
    );
  });
});
