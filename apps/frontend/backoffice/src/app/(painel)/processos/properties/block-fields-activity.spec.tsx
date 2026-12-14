import { screen } from '@testing-library/react';

import { readyChoices } from '../activity-choices-test-kit';
import type { BlockData, Graph } from '../model/blocks';
import { block } from '../model/test-graph';
import { renderBlock } from './block-properties-test-kit';

interface SingleBlockParams {
  readonly type: string;
  readonly data?: Partial<BlockData>;
}

function singleBlock({ type, data }: SingleBlockParams): Graph {
  return {
    nodes: [block({ id: 'call', type, data: { label: 'Registrar', ...data } })],
    edges: [],
  };
}

const AUTOMATED_FREE_TEXT = [
  'Sistema',
  'Operação',
  'Entradas',
  'Saídas esperadas',
];
const MESSAGE_FREE_TEXT = ['Destinatário', 'Canal', 'Conteúdo ou modelo'];

const OLD_TEXT: Partial<BlockData> = {
  system: 'ERP',
  operation: 'Registrar pedido',
  inputs: 'pedido',
  outputs: 'protocolo',
  recipient: 'cliente',
  channel: 'email',
  content: 'Olá',
};

describe('BlockFields: campos de texto livre e atividade', () => {
  it.each([
    ['automated-task', AUTOMATED_FREE_TEXT],
    ['send-message', MESSAGE_FREE_TEXT],
  ])(
    'esconde os campos livres do %s quando a atividade está escolhida',
    (type, labels) => {
      const commands = renderBlock({
        graph: singleBlock({
          type,
          data: { ...OLD_TEXT, activityType: 'email.send.v1' },
        }),
        nodeId: 'call',
        choices: readyChoices(),
      });

      for (const label of labels) {
        expect(screen.queryByLabelText(label)).toBeNull();
      }
      expect(screen.getByLabelText('Descrição')).toBeTruthy();
      expect(screen.getByLabelText('Atividade')).toBeTruthy();
      expect(commands.updateBlock).not.toHaveBeenCalled();
    },
  );

  it.each([
    ['automated-task', AUTOMATED_FREE_TEXT],
    ['send-message', MESSAGE_FREE_TEXT],
  ])(
    'mostra os campos livres do %s enquanto não há atividade escolhida',
    (type, labels) => {
      renderBlock({
        graph: singleBlock({ type, data: OLD_TEXT }),
        nodeId: 'call',
        choices: readyChoices(),
      });

      for (const label of labels) {
        expect(screen.getByLabelText(label)).toBeTruthy();
      }
    },
  );

  it('trata a atividade em branco como não escolhida', () => {
    renderBlock({
      graph: singleBlock({
        type: 'send-message',
        data: { ...OLD_TEXT, activityType: '  ' },
      }),
      nodeId: 'call',
      choices: readyChoices(),
    });

    for (const label of MESSAGE_FREE_TEXT) {
      expect(screen.getByLabelText(label)).toBeTruthy();
    }
  });

  it('esconde os campos livres também quando a atividade gravada não está mais no catálogo', () => {
    renderBlock({
      graph: singleBlock({
        type: 'automated-task',
        data: { ...OLD_TEXT, activityType: 'removida.v1' },
      }),
      nodeId: 'call',
      choices: readyChoices(),
    });

    for (const label of AUTOMATED_FREE_TEXT) {
      expect(screen.queryByLabelText(label)).toBeNull();
    }
  });
});
