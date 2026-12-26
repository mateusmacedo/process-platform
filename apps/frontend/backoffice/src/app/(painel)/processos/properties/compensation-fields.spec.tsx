import { fireEvent, screen } from '@testing-library/react';

import type { BlockData, BlockKind } from '../model/blocks';
import { block } from '../model/test-graph';
import { renderBlock } from './block-properties-test-kit';

const TEXT = 'Como desfazer esta etapa se o processo for cancelado';
const WHO = 'Quem desfaz';

function renderStep(type: BlockKind, data: Partial<BlockData> = {}) {
  return renderBlock({
    graph: { nodes: [block({ id: 'step', type, data })], edges: [] },
    nodeId: 'step',
  });
}

describe('BlockProperties: compensação', () => {
  it.each([
    'human-task',
    'approval',
    'automated-task',
    'send-message',
  ] as const)(
    'oferece o texto da compensação na etapa %s, sem cortar o que passa do limite',
    (type) => {
      renderStep(type);

      const field = screen.getByLabelText(TEXT);

      expect(field.hasAttribute('maxlength')).toBe(false);
      expect(
        screen.getByText(/Sem texto, a etapa concluída não é desfeita/),
      ).toBeTruthy();
    },
  );

  it.each(['task', 'timer', 'wait-event', 'end'] as const)(
    'não oferece a compensação na etapa %s',
    (type) => {
      renderStep(type);

      expect(screen.queryByLabelText(TEXT)).toBeNull();
    },
  );

  it('grava o texto que a pessoa escreve', () => {
    const commands = renderStep('human-task');

    fireEvent.change(screen.getByLabelText(TEXT), {
      target: { value: 'Cancelar a reserva' },
    });

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'step',
      patch: { compensation: 'Cancelar a reserva' },
    });
  });

  it.each([
    ['sem texto', {}],
    ['com o texto em branco', { compensation: '   ' }],
  ])('não pergunta quem desfaz %s', (_name, data) => {
    renderStep('human-task', data);

    expect(screen.queryByLabelText(WHO)).toBeNull();
  });

  it('com texto, pergunta quem desfaz e começa pelo responsável do cartão, sem "qualquer membro"', () => {
    renderStep('human-task', { compensation: 'Cancelar a reserva' });

    const who = screen.getByLabelText(WHO) as HTMLSelectElement;
    const options = Array.from(who.options).map((option) => option.textContent);

    expect(who.value).toBe('card-assignee');
    expect(options).toEqual([
      'Um papel do espaço',
      'Uma pessoa do espaço',
      'O responsável do cartão',
    ]);
    expect(
      screen.getByText(
        'A tarefa de desfazer vai para a pessoa responsável pelo cartão quando o processo é cancelado.',
      ),
    ).toBeTruthy();
  });

  it('escolher um papel grava o responsável da compensação', () => {
    const commands = renderStep('approval', {
      compensation: 'Estornar o pagamento',
    });

    fireEvent.change(screen.getByLabelText(WHO), { target: { value: 'role' } });
    expect(commands.updateBlock).toHaveBeenLastCalledWith({
      nodeId: 'step',
      patch: { compensationAssignee: { kind: 'role' } },
    });
  });

  it('mostra o responsável gravado e, ao voltar ao cartão, apaga o campo em vez de gravá-lo', () => {
    const commands = renderStep('approval', {
      compensation: 'Estornar o pagamento',
      compensationAssignee: { kind: 'person', id: 'p-1' },
    });

    expect((screen.getByLabelText(WHO) as HTMLSelectElement).value).toBe(
      'person',
    );
    fireEvent.change(screen.getByLabelText(WHO), {
      target: { value: 'card-assignee' },
    });

    expect(commands.updateBlock).toHaveBeenLastCalledWith({
      nodeId: 'step',
      patch: { compensationAssignee: undefined },
    });
  });

  it('o responsável da tarefa segue com "qualquer membro" como padrão', () => {
    renderStep('human-task');

    expect(
      (screen.getByLabelText('Responsável') as HTMLSelectElement).value,
    ).toBe('anyone');
  });
});
