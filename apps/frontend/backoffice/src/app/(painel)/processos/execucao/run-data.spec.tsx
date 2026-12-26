import { fireEvent, render, screen } from '@testing-library/react';

import { RunDataList } from './run-data';

const run = {
  data: new Map([
    ['t1', { values: { nome: 'Ana' }, exit: null, note: null, inputs: {} }],
  ]),
};

const documentText = JSON.stringify({
  graph: {
    nodes: [
      {
        id: 't1',
        type: 'task',
        data: {
          label: 'Pedido',
          fields: [{ id: 'f1', label: 'Nome', type: 'text', key: 'nome' }],
        },
      },
    ],
  },
});

function show(data: unknown) {
  return render(
    <RunDataList
      run={data as never}
      documentText={documentText}
      workspaceId="w-1"
    />,
  );
}

describe('RunDataList', () => {
  it('mostra etapa, campo e valor de cada dado da execução', () => {
    show(run);
    fireEvent.click(
      screen.getByRole('button', { name: 'Dados do processo (1 etapa)' }),
    );
    expect(screen.getByText('Pedido')).toBeTruthy();
    expect(screen.getByText('Nome')).toBeTruthy();
    expect(screen.getByText('Ana')).toBeTruthy();
  });

  it.each([{ data: null }, { data: new Map() }])(
    'não mostra nada sem dados',
    (empty) => {
      const { container } = show(empty);
      expect(container.innerHTML).toBe('');
    },
  );

  it('na chamada de outro processo, mostra os dados enviados e os que voltaram', () => {
    const called = {
      data: new Map([
        [
          'pedido',
          {
            values: { recibo: 'R-9' },
            exit: null,
            note: null,
            inputs: { valor: 1500 },
          },
        ],
      ]),
    };

    show(called);
    fireEvent.click(
      screen.getByRole('button', { name: 'Dados do processo (1 etapa)' }),
    );

    expect(screen.getByText('Entrada: valor')).toBeTruthy();
    expect(screen.getByText('1500')).toBeTruthy();
    expect(screen.getByText('R-9')).toBeTruthy();
  });
});
