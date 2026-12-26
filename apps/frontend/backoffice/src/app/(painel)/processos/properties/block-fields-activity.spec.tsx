import { fireEvent, screen, within } from '@testing-library/react';

import { readyChoices } from '../activity-choices-test-kit';
import { MISSING_SEND } from '../activity-problems';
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
const OLD_MESSAGE_TITLE = 'Textos antigos do envio';

const OLD_TEXT: Partial<BlockData> = {
  system: 'ERP',
  operation: 'Registrar pedido',
  inputs: 'pedido',
  outputs: 'protocolo',
  recipient: 'cliente',
  channel: 'email',
  content: 'Olá',
};

describe('BlockFields: envio de uma mensagem declarada', () => {
  it('mostra a mensagem no lugar da atividade e dos textos antigos', () => {
    renderBlock({
      graph: singleBlock({
        type: 'send-message',
        data: { ...OLD_TEXT, messageRef: 'm-pedido' },
      }),
      nodeId: 'call',
      choices: readyChoices(),
    });

    expect(screen.getByLabelText('Mensagem')).toBeTruthy();
    expect(screen.queryByLabelText('Atividade')).toBeNull();
    expect(screen.queryByText(OLD_MESSAGE_TITLE)).toBeNull();
  });

  it('sem mensagem, oferece as duas formas e diz o que falta', () => {
    renderBlock({
      graph: singleBlock({ type: 'send-message' }),
      nodeId: 'call',
      choices: readyChoices(),
    });

    expect(screen.getByLabelText('Mensagem')).toBeTruthy();
    expect(screen.getByLabelText('Atividade')).toBeTruthy();
    expect(screen.getByText(MISSING_SEND)).toBeTruthy();
  });
});

describe('BlockFields: tarefa de recebimento', () => {
  it('só tem a descrição, a mensagem e o marco', () => {
    renderBlock({
      graph: singleBlock({ type: 'receive-task' }),
      nodeId: 'call',
      choices: readyChoices(),
    });

    expect(screen.getByLabelText('Descrição')).toBeTruthy();
    expect(screen.getByLabelText('Mensagem')).toBeTruthy();
    expect(screen.queryByLabelText('Atividade')).toBeNull();
    expect(screen.queryByLabelText('Chave nas expressões')).toBeNull();
  });
});

describe('BlockFields: campos de texto livre e atividade', () => {
  it('esconde os campos livres da tarefa automatizada quando a atividade está escolhida', () => {
    const commands = renderBlock({
      graph: singleBlock({
        type: 'automated-task',
        data: { ...OLD_TEXT, activityType: 'email.send.v1' },
      }),
      nodeId: 'call',
      choices: readyChoices(),
    });

    for (const label of AUTOMATED_FREE_TEXT) {
      expect(screen.queryByLabelText(label)).toBeNull();
    }
    expect(screen.getByLabelText('Descrição')).toBeTruthy();
    expect(screen.getByLabelText('Atividade')).toBeTruthy();
    expect(commands.updateBlock).not.toHaveBeenCalled();
  });

  it.each([undefined, '  '])(
    'mostra os campos livres da tarefa automatizada enquanto a atividade é "%s"',
    (activityType) => {
      renderBlock({
        graph: singleBlock({
          type: 'automated-task',
          data: { ...OLD_TEXT, activityType },
        }),
        nodeId: 'call',
        choices: readyChoices(),
      });

      for (const label of AUTOMATED_FREE_TEXT) {
        expect(screen.getByLabelText(label)).toBeTruthy();
      }
    },
  );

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

describe('BlockFields: textos antigos do envio de mensagem', () => {
  it('não oferece canal, destinatário nem conteúdo no envio novo', () => {
    renderBlock({
      graph: singleBlock({ type: 'send-message' }),
      nodeId: 'call',
      choices: readyChoices(),
    });

    expect(screen.getByLabelText('Atividade')).toBeTruthy();
    expect(screen.queryByText('Canal')).toBeNull();
    expect(screen.queryByText('Destinatário')).toBeNull();
    expect(screen.queryByText('Conteúdo ou modelo')).toBeNull();
    expect(screen.queryByText(OLD_MESSAGE_TITLE)).toBeNull();
  });

  it('mostra como texto o que o rascunho antigo trouxe e limpa só quando a pessoa pede', () => {
    const commands = renderBlock({
      graph: singleBlock({ type: 'send-message', data: OLD_TEXT }),
      nodeId: 'call',
      choices: readyChoices(),
    });

    const old = screen.getByRole('region', { name: OLD_MESSAGE_TITLE });
    expect(within(old).getByText('cliente')).toBeTruthy();
    expect(within(old).getByText('E-mail')).toBeTruthy();
    expect(within(old).getByText('Olá')).toBeTruthy();
    expect(old.textContent).toContain('não enviam nada');
    expect(within(old).queryByRole('combobox')).toBeNull();
    expect(commands.updateBlock).not.toHaveBeenCalled();

    fireEvent.click(within(old).getByRole('button', { name: 'Limpar Canal' }));

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'call',
      patch: { channel: undefined },
    });
  });

  it('mostra só o texto que existe', () => {
    renderBlock({
      graph: singleBlock({
        type: 'send-message',
        data: { recipient: 'cliente' },
      }),
      nodeId: 'call',
      choices: readyChoices(),
    });

    const old = screen.getByRole('region', { name: OLD_MESSAGE_TITLE });
    expect(within(old).getAllByRole('button')).toHaveLength(1);
  });

  it('esconde os textos antigos com a atividade escolhida', () => {
    renderBlock({
      graph: singleBlock({
        type: 'send-message',
        data: { ...OLD_TEXT, activityType: 'email.send.v1' },
      }),
      nodeId: 'call',
      choices: readyChoices(),
    });

    expect(screen.queryByText(OLD_MESSAGE_TITLE)).toBeNull();
  });
});
