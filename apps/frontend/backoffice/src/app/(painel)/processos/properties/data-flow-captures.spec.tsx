import { fireEvent, screen } from '@testing-library/react';

import type { BlockData, Graph } from '../model/blocks';
import type { Declarations } from '../model/declarations';
import { EVENT_DECLARATIONS } from '../model/declarations-test-kit';
import { STRUCTURED_DECLARATIONS } from '../model/structured-payload-test-kit';
import { block, link } from '../model/test-graph';
import { renderBlock } from './block-properties-test-kit';

const WAIT_ID = 'espera';

/** Uma espera que recebe o pedido e guarda os dados dele na chave `recebido`, antes da tarefa que os lê. */
function waitThenTask(data: Partial<BlockData> = {}): Graph {
  return {
    nodes: [
      block({
        id: WAIT_ID,
        type: 'wait-event',
        data: {
          label: 'Esperar pedido',
          eventDefinitions: [
            { id: 'd-1', type: 'message', messageRef: 'm-pedido' },
          ],
          eventOutputs: [{ definitionId: 'd-1', key: 'recebido' }],
          ...data,
        },
      }),
      block({ id: 'tarefa', type: 'task', data: { label: 'Conferir' } }),
    ],
    edges: [link({ source: WAIT_ID, target: 'tarefa' })],
  };
}

const open = (graph: Graph, declarations: Declarations = EVENT_DECLARATIONS) =>
  renderBlock({ graph, nodeId: 'tarefa', declarations });
const copy = (path: string) =>
  fireEvent.click(screen.getByRole('button', { name: `Copiar ${path}` }));

describe('chave de um dado capturado por um evento', () => {
  it('não vira a chave do bloco que o capturou', () => {
    const commands = open(waitThenTask());

    copy('etapas.recebido.motivo');

    expect(commands.updateBlock).not.toHaveBeenCalled();
    expect(commands.updateStepField).not.toHaveBeenCalled();
  });

  it('copia o caminho por dentro do objeto, com o nome dele à vista, sem gravar chave', () => {
    const commands = open(waitThenTask(), STRUCTURED_DECLARATIONS);

    expect(screen.getByText('Cliente: Endereço: Cidade')).toBeDefined();
    copy('etapas.recebido.cliente.endereco.cidade');
    copy('etapas.recebido.itens');

    expect(commands.updateBlock).not.toHaveBeenCalled();
    expect(commands.updateStepField).not.toHaveBeenCalled();
  });

  it('a do próprio bloco segue gravada quando é o dado dele que se copia', () => {
    const commands = open(waitThenTask());

    copy('etapas.esperar_pedido.saida');

    expect(commands.updateBlock).toHaveBeenCalledExactlyOnceWith({
      nodeId: WAIT_ID,
      patch: { key: 'esperar_pedido' },
    });
  });
});
