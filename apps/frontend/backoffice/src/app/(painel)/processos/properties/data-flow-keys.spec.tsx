import { fireEvent, screen } from '@testing-library/react';
import type { StepField } from '@/shared/process/fields';
import { block } from '../model/test-graph';
import { decision, flowWith, renderBlock } from './data-flow-test-kit';

describe('chave do bloco', () => {
  it('mostra a chave sugerida pelo título e como os blocos seguintes leem os dados', () => {
    renderBlock({ graph: flowWith(decision()), nodeId: 'pedido' });

    const input = screen.getByLabelText('Chave nas expressões');

    expect(input.getAttribute('placeholder')).toBe('pedido');
    expect(screen.getByText('etapas.pedido')).toBeTruthy();
  });

  it('grava a chave escrita', () => {
    const commands = renderBlock({
      graph: flowWith(decision()),
      nodeId: 'pedido',
    });

    fireEvent.change(screen.getByLabelText('Chave nas expressões'), {
      target: { value: 'compra' },
    });

    expect(commands.updateBlock).toHaveBeenLastCalledWith({
      nodeId: 'pedido',
      patch: { key: 'compra' },
    });
  });

  it('tira a chave escrita quando o campo é apagado, e a sugerida volta a valer', () => {
    const keyed = block({
      id: 'x',
      type: 'task',
      data: { label: 'Revisar', key: 'revisao' },
    });
    const commands = renderBlock({ graph: flowWith(keyed), nodeId: 'x' });

    fireEvent.change(screen.getByLabelText('Chave nas expressões'), {
      target: { value: '' },
    });

    expect(commands.updateBlock).toHaveBeenLastCalledWith({
      nodeId: 'x',
      patch: { key: undefined },
    });
  });

  it('explica o formato quando a chave escrita não serve', () => {
    const subject = block({
      id: 'x',
      type: 'task',
      data: { label: 'X', key: 'Minha chave' },
    });

    renderBlock({ graph: flowWith(subject), nodeId: 'x' });

    expect(
      screen.getByText(
        'Use letras minúsculas, números e "_", começando por letra.',
      ),
    ).toBeTruthy();
  });

  it('não oferece a chave no bloco de passagem', () => {
    const timer = block({ id: 't', type: 'timer' });

    renderBlock({ graph: flowWith(timer), nodeId: 't' });

    expect(screen.queryByLabelText('Chave nas expressões')).toBeNull();
  });
});

describe('chave e valor inicial dos campos', () => {
  const total: StepField = {
    id: 'f-total',
    label: 'Total',
    type: 'number',
    required: false,
    initial: 'etapas.pedido.desconto',
  };
  const review = block({
    id: 'revisar',
    type: 'task',
    data: { label: 'Revisar', fields: [total] },
  });

  it('mostra a chave sugerida e grava a escrita e o valor inicial', () => {
    const commands = renderBlock({
      graph: flowWith(review),
      nodeId: 'revisar',
    });
    const key = screen.getByLabelText('Chave do campo Total');

    expect(key.getAttribute('placeholder')).toBe('total');
    fireEvent.change(key, { target: { value: 'soma' } });
    expect(commands.updateStepField).toHaveBeenLastCalledWith({
      nodeId: 'revisar',
      fieldId: 'f-total',
      patch: { key: 'soma' },
    });

    fireEvent.change(screen.getByLabelText('Valor inicial do campo Total'), {
      target: { value: 'etapas.pedido.valor * 2' },
    });
    expect(commands.updateStepField).toHaveBeenLastCalledWith({
      nodeId: 'revisar',
      fieldId: 'f-total',
      patch: { initial: 'etapas.pedido.valor * 2' },
    });
  });

  it('mostra junto do campo o problema do valor inicial que a validação do serviço devolveu', () => {
    renderBlock({
      graph: flowWith(review),
      nodeId: 'revisar',
      issues: [
        {
          key: 'field-initial:revisar:f-total',
          nodeId: 'revisar',
          severity: 'error',
          message:
            'Revisar: o valor inicial do campo Total: o bloco Pedido não tem o dado "desconto".',
        },
      ],
    });

    const input = screen.getByLabelText('Valor inicial do campo Total');

    expect(input.getAttribute('aria-invalid')).toBe('true');
  });
});
