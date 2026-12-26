import { fireEvent, render, screen } from '@testing-library/react';

import type { OfferedStep } from '../model/data-catalog';
import { AvailableData } from './available-data';

const ORDER: OfferedStep = {
  nodeId: 'n-1',
  key: 'pedido',
  name: 'Pedido',
  data: [{ key: 'quantidade', label: 'Quantidade', type: 'number' }],
};

describe('AvailableData', () => {
  it('lista o dado de um bloco anterior e avisa o dado copiado', () => {
    const onPick = vi.fn();
    render(<AvailableData inputs={[]} onPick={onPick} steps={[ORDER]} />);

    fireEvent.click(
      screen.getByRole('button', { name: 'Copiar etapas.pedido.quantidade' }),
    );

    expect(onPick).toHaveBeenCalledWith({
      nodeId: 'n-1',
      stepKey: 'pedido',
      dataKey: 'quantidade',
      fieldId: undefined,
    });
  });

  it('diz como escrever um número como texto quando há dado para ler', () => {
    render(<AvailableData inputs={[]} onPick={vi.fn()} steps={[ORDER]} />);

    expect(screen.getByText(/Todo número é decimal/).textContent).toBe(
      'Todo número é decimal: string(dado) escreve 3.0, e string(int(dado)) escreve 3.',
    );
  });

  it('diz como ler os dados da etapa que se repete, só junto dela', () => {
    const note = 'Cada dado é uma lista.';
    const quote: OfferedStep = {
      nodeId: 'n-2',
      key: 'cotar',
      name: 'Cotar',
      data: [{ key: 'preco', label: 'Preço', type: 'list' }],
      note,
    };
    render(
      <AvailableData inputs={[]} onPick={vi.fn()} steps={[ORDER, quote]} />,
    );

    expect(screen.getByText(note).previousElementSibling?.textContent).toBe(
      'Cotar',
    );
  });

  it('não repete a dica quando nenhum bloco oferece dado', () => {
    render(<AvailableData inputs={[]} onPick={vi.fn()} steps={[]} />);

    expect(screen.queryByText(/Todo número é decimal/)).toBeNull();
    expect(
      screen.getByText(/Nenhum bloco anterior oferece dados/),
    ).toBeTruthy();
  });

  it('diz o texto de quem a usa quando não há dado a oferecer', () => {
    render(
      <AvailableData
        inputs={[]}
        onPick={vi.fn()}
        steps={[]}
        emptyText="O processo não oferece dados."
      />,
    );

    expect(screen.getByText('O processo não oferece dados.')).toBeTruthy();
  });
});
