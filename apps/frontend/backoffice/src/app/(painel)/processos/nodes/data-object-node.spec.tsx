import { screen } from '@testing-library/react';

import { EMPTY_DECLARATIONS } from '../model/declarations';
import { mockReactFlow } from '../react-flow-test-setup';
import { partOf, renderNode } from './node-test-kit';

mockReactFlow();

const LIST_MARKER = '.process-marker--multi-instance';

describe('DataObjectNode', () => {
  it('desenha a folha de canto dobrado, com o nome fora dela', () => {
    const { container } = renderNode({
      type: 'data-object',
      data: { label: 'Pedido' },
    });
    const shape = partOf(container, '.process-shape');

    expect(partOf(container, '.process-symbol__sheet').tagName).toBe('svg');
    expect(shape.contains(screen.getByText('Pedido'))).toBe(false);
    expect(container.querySelector(LIST_MARKER)).toBeNull();
  });

  it('dá à folha três quartos da altura de largura', () => {
    const { container } = renderNode({ type: 'data-object' });
    const { style } = partOf(container, '.process-element');

    expect(style.getPropertyValue('--process-shape-width')).toBe('36px');
    expect(style.getPropertyValue('--process-shape-height')).toBe('48px');
  });

  it('mostra as três barras na lista e o item de dados que ele representa', () => {
    const { container } = renderNode({
      type: 'data-object',
      data: { label: 'Recibos', collection: true, itemRef: 'recibo' },
    });

    expect(partOf(container, LIST_MARKER)).toBeTruthy();
    expect(screen.getByText('recibo')).toBeTruthy();
  });

  it('mostra as três barras quando o item que ele representa é uma lista', () => {
    const { container } = renderNode({
      type: 'data-object',
      data: { label: 'Recibos', itemRef: 'recibos' },
      declarations: {
        ...EMPTY_DECLARATIONS,
        itemDefinitions: [{ id: 'recibos', collection: true }],
      },
    });

    expect(partOf(container, LIST_MARKER)).toBeTruthy();
  });

  it('dá nome ao ponto em que é gravado e ao ponto em que é lido', () => {
    renderNode({ type: 'data-object', data: { label: 'Pedido' } });

    expect(
      screen.getByLabelText('Ponto de gravação de Pedido').dataset.handleid,
    ).toBe('in');
    expect(
      screen.getByLabelText('Ponto de leitura de Pedido').dataset.handleid,
    ).toBe('out');
  });
});
