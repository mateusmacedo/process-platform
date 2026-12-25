import { fireEvent, screen, within } from '@testing-library/react';

import { fakeProcessApi } from '@/shared/api/process-api-fake';
import type { OperationInUse } from '@/shared/api/process-contract';
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';

import { payloadOfText } from '../document-payload';
import { SERVICE_DECLARATIONS } from '../model/declarations-test-kit';
import { DOCUMENT_VERSION } from '../model/document';
import { serializeDocument } from '../model/draft';
import { block, link } from '../model/test-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { RunDiagram } from './run-diagram';
import { renderRunScreen } from './run-screen-test-kit';

mockReactFlow();

const DRAWING =
  payloadOfText(
    serializeDocument({
      version: DOCUMENT_VERSION,
      lanes: [],
      graph: {
        nodes: [
          block({ id: 'start', type: 'start', data: { label: 'Início' } }),
          block({
            id: 'reservar',
            type: 'automated-task',
            data: { label: 'Reservar', operationRef: 'o-reservar' },
          }),
          block({
            id: 'esperar',
            type: 'wait-event',
            data: {
              label: 'Esperar',
              eventDefinitions: [
                { id: 'd-1', type: 'message', messageRef: 'm-aviso' },
              ],
            },
          }),
          block({ id: 'end', type: 'end', data: { label: 'Encerrar' } }),
        ],
        edges: [
          link({ source: 'start', target: 'reservar' }),
          link({ source: 'reservar', target: 'esperar' }),
          link({ source: 'esperar', target: 'end' }),
        ],
      },
      declarations: SERVICE_DECLARATIONS,
    }),
  ) ?? {};

const OPERATIONS: readonly OperationInUse[] = [
  {
    path: [],
    nodeId: 'reservar',
    definitionId: null,
    interfaceRef: 'i-estoque',
    operationRef: 'o-reservar',
    chosen: true,
  },
  {
    path: [],
    nodeId: 'esperar',
    definitionId: 'd-1',
    interfaceRef: 'platform.messages.v1',
    operationRef: 'platform.message.m-aviso.v1',
    chosen: false,
  },
];

async function openBlock(name: string) {
  renderRunScreen({
    runs: fakeRunApi([fakeRun()]),
    processes: fakeProcessApi([
      {
        id: 'p-1',
        name: 'Compras',
        versions: [{ document: DRAWING, operations: OPERATIONS }],
      },
    ]),
    children: <RunDiagram runId="run-1" />,
  });
  fireEvent.click(
    await screen.findByRole('group', { name: new RegExp(`: ${name}\\b`) }),
  );
  return screen.findByRole('complementary', { name });
}

const SECTION = { name: 'Operação do serviço' };

describe('RunDiagram: operação do serviço', () => {
  it('diz a operação escolhida no bloco, com a interface dela', async () => {
    const panel = await openBlock('Reservar');

    expect(within(panel).getByRole('region', SECTION).textContent).toContain(
      '"Reservar itens", de "Estoque" (escolhida no desenho)',
    );
  });

  it('diz a que vale sem escolha, com a mensagem da definição', async () => {
    const panel = await openBlock('Esperar');

    expect(within(panel).getByRole('region', SECTION).textContent).toContain(
      'Mensagem "aviso": "aviso", de "Mensagens da plataforma" (sem escolha no desenho)',
    );
  });

  it('não fala de operação no bloco que não chama nenhuma', async () => {
    const panel = await openBlock('Encerrar');

    expect(within(panel).queryByRole('region', SECTION)).toBeNull();
  });
});
