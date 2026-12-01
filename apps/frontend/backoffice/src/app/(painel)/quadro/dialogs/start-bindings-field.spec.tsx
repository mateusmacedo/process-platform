import { fireEvent, render, screen, within } from '@testing-library/react';

import type { BoardStartBinding } from '../model/board';
import { boardProcess } from '../model/process-test-data';
import { published, seedCatalog } from '../process-test-kit';
import { StartBindingsField } from './start-bindings-field';

const lanes = [
  { id: 'todo', title: 'A fazer', cards: [] },
  { id: 'doing', title: 'Em andamento', cards: [] },
  { id: 'done', title: 'Concluído', cards: [] },
];
const cardTypes = [{ id: 'order', name: 'Pedido', color: 'primary' }] as const;
const any: BoardStartBinding = {
  id: 'start-1',
  laneId: 'doing',
  process: boardProcess(),
};

function renderField(bindings: readonly BoardStartBinding[] = []) {
  const onChange = vi.fn();
  render(
    <StartBindingsField
      lanes={lanes}
      doneLaneId="done"
      cardTypes={cardTypes}
      bindings={bindings}
      onChange={onChange}
    />,
  );
  return onChange;
}

async function openForm() {
  fireEvent.click(
    screen.getByRole('button', { name: 'Adicionar início automático' }),
  );
  return screen.findByLabelText('Processo a iniciar');
}

describe('StartBindingsField', () => {
  beforeEach(() => {
    localStorage.clear();
    seedCatalog([
      published({ id: 'process-1', name: 'Atendimento', versions: 2 }),
    ]);
  });

  it('adiciona um início automático com o tipo, a coluna e a última versão do processo', async () => {
    const onChange = renderField();
    await openForm();

    const lane = screen.getByLabelText('Coluna de entrada');
    expect(
      within(lane).queryByRole('option', { name: 'Concluído' }),
    ).toBeNull();
    fireEvent.change(screen.getByLabelText('Tipo de card'), {
      target: { value: 'order' },
    });
    fireEvent.change(lane, { target: { value: 'doing' } });
    fireEvent.click(screen.getByRole('button', { name: 'Adicionar' }));

    expect(onChange).toHaveBeenCalledWith([
      {
        id: 'start-1',
        laneId: 'doing',
        typeKey: 'order',
        process: expect.objectContaining({
          definitionId: 'process-1',
          name: 'Atendimento',
          version: 2,
        }),
      },
    ]);
  });

  it('recusa o segundo início automático para o mesmo tipo na mesma coluna', async () => {
    const onChange = renderField([any]);
    await openForm();

    fireEvent.change(screen.getByLabelText('Coluna de entrada'), {
      target: { value: 'doing' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Adicionar' }));

    expect(
      screen.getByText(
        'Já existe um início automático para esse tipo nessa coluna.',
      ),
    ).toBeTruthy();
    expect(onChange).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
    expect(screen.queryByLabelText('Processo a iniciar')).toBeNull();
  });

  it('lista os inícios automáticos em uma frase e tira o escolhido', () => {
    const onChange = renderField([any]);
    const text =
      'Qualquer card que entra em Em andamento inicia Processo (versão 1)';

    expect(screen.getByText(text)).toBeTruthy();
    fireEvent.click(
      screen.getByRole('button', {
        name: `Tirar o início automático: ${text}`,
      }),
    );

    expect(onChange).toHaveBeenCalledWith([]);
  });

  it('diz quando não há processo publicado para usar', async () => {
    seedCatalog([]);
    renderField();
    fireEvent.click(
      screen.getByRole('button', { name: 'Adicionar início automático' }),
    );

    expect(await screen.findByText(/Nenhum processo publicado/)).toBeTruthy();
    expect(screen.getByText('Nenhum início automático.')).toBeTruthy();
  });
});
