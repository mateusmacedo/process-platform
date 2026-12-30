import { waitFor } from '@testing-library/react';

import { activateReporter, type ClientEvent } from '@/shared/api/client-events';

import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';

import { payloadOfText } from '../document-payload';
import { DOCUMENT_VERSION } from '../model/document';
import { serializeDocument } from '../model/draft';
import { block, link } from '../model/test-graph';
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

describe('tela pronta no diagrama da execução', () => {
  it('relata a tela pronta quando o diagrama aparece', async () => {
    const events: ClientEvent[] = [];
    const deactivate = activateReporter({
      report: (event) => events.push(event),
      screenRoute: () => '/processos/execucao',
      leave: () => undefined,
      stop: () => undefined,
    });

    renderRunScreen({
      runs: fakeRunApi([RUN]),
      processes: processes(),
      children: <RunDiagram runId="run-1" />,
    });

    await waitFor(() =>
      expect(events).toEqual([
        {
          kind: 'screen_ready',
          route: '/processos/execucao',
          durationMs: expect.any(Number),
        },
      ]),
    );
    deactivate();
  });
});
