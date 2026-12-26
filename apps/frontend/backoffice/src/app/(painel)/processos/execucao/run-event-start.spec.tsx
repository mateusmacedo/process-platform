/** A execução que um evento começou e a Decisão por evento, na tela da execução. */
import { fireEvent, screen } from '@testing-library/react';

import { fakeProcessApi } from '@/shared/api/process-api-fake';
import {
  fakeRun,
  fakeRunApi,
  fakeTimelineEntry,
} from '@/shared/api/run-api-fake';

import { payloadOfText } from '../document-payload';
import { EMPTY_DECLARATIONS } from '../model/declarations';
import { DOCUMENT_VERSION } from '../model/document';
import { serializeDocument } from '../model/draft';
import { block, link } from '../model/test-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { RunDiagram } from './run-diagram';
import { renderRunScreen } from './run-screen-test-kit';

mockReactFlow();

const DRAWING = serializeDocument({
  version: DOCUMENT_VERSION,
  lanes: [],
  graph: {
    nodes: [
      block({
        id: 'pedido',
        type: 'start',
        data: {
          label: 'Pedido chegou',
          eventDefinitions: [{ id: 'd-1', type: 'message', messageRef: 'm-1' }],
        },
      }),
      block({
        id: 'esperar',
        type: 'event-gateway',
        data: { label: 'Resposta ou prazo' },
      }),
      block({ id: 'prazo', type: 'timer', data: { label: 'Prazo' } }),
    ],
    edges: [
      link({ source: 'pedido', target: 'esperar' }),
      link({ source: 'esperar', target: 'prazo' }),
    ],
  },
  declarations: {
    ...EMPTY_DECLARATIONS,
    messages: [{ id: 'm-1', name: 'pedido.recebido' }],
  },
});

const START = {
  step: 'pedido',
  name: 'Pedido chegou',
  kind: 'message',
  eventName: 'pedido.recebido',
} as const;

const STARTED = fakeTimelineEntry({
  eventId: 'e-1',
  type: 'run.started.v1',
  body: { trigger: 'event' },
});

const TAKEN = fakeTimelineEntry({
  eventId: 'e-3',
  type: 'run.start-taken.v1',
  body: {
    step: 'pedido',
    stepName: 'Pedido chegou',
    trigger: 'message',
    eventName: 'pedido.recebido',
  },
});

const DECIDED = fakeTimelineEntry({
  eventId: 'e-2',
  type: 'run.event-race-decided.v1',
  body: {
    step: 'esperar',
    stepName: 'Resposta ou prazo',
    winner: { step: 'resposta', stepName: 'Resposta chegou' },
    lost: [{ step: 'prazo', stepName: 'Prazo' }],
  },
});

const STARTED_TEXT = 'pela mensagem pedido.recebido, no Início "Pedido chegou"';

function renderStarted() {
  const run = fakeRun({ trigger: 'event', start: START, activations: [] });
  const runs = fakeRunApi([run]);
  runs.setTimeline(run.runId, [DECIDED, TAKEN, STARTED]);
  return renderRunScreen({
    runs,
    processes: fakeProcessApi([
      {
        id: 'p-1',
        name: 'Compras',
        versions: [{ document: payloadOfText(DRAWING) ?? {} }],
      },
    ]),
    children: <RunDiagram runId="run-1" />,
  });
}

describe('execução que um evento começou', () => {
  it('diz a mensagem e o Início na situação e na linha do tempo, com os nomes', async () => {
    renderStarted();

    expect(
      await screen.findByText(
        (text) => text.startsWith('Iniciada em') && text.includes(STARTED_TEXT),
      ),
    ).toBeTruthy();
    expect(screen.getByText('Processo iniciado por um evento')).toBeTruthy();
    expect(screen.getByText(`Começou ${STARTED_TEXT}`)).toBeTruthy();
  });

  it('diz na linha do tempo e no bloco o que ocorreu primeiro e o que saiu da espera', async () => {
    renderStarted();

    expect(
      await screen.findByText(
        'Decisão "Resposta ou prazo" seguiu por Resposta chegou, o primeiro evento a ocorrer. Saiu da espera: Prazo.',
      ),
    ).toBeTruthy();
    fireEvent.click(
      await screen.findByRole('group', { name: /^Decisão por evento: / }),
    );
    expect(
      await screen.findByText(/Primeiro evento a ocorrer: Resposta chegou/),
    ).toBeTruthy();
    fireEvent.click(
      screen.getByRole('group', { name: /^(?!Conexão).*: Prazo/ }),
    );
    expect(
      await screen.findByText(
        /Saiu da espera: Resposta chegou ocorreu primeiro/,
      ),
    ).toBeTruthy();
  });
});
