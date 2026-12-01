import { fireEvent, render, screen } from '@testing-library/react';

import { LANE_WIDTH } from '../model/document';
import { LanesEditor } from './lanes-editor';

function commandsMock() {
  return {
    addLane: vi.fn(),
    renameLane: vi.fn(),
    moveLane: vi.fn(),
    resizeLane: vi.fn(),
  };
}

describe('LanesEditor', () => {
  it('cria, renomeia e reordena as raias', () => {
    const commands = commandsMock();
    render(
      <LanesEditor
        lanes={[
          { id: 'a', name: 'Vendas', width: LANE_WIDTH },
          { id: 'b', name: 'Financeiro', width: LANE_WIDTH },
        ]}
        commands={commands}
      />,
    );

    fireEvent.change(screen.getByLabelText('Nome da raia 1'), {
      target: { value: 'Comercial' },
    });
    fireEvent.click(
      screen.getByRole('button', { name: 'Mover Financeiro para a esquerda' }),
    );
    fireEvent.click(screen.getByRole('button', { name: 'Adicionar raia' }));

    expect(commands.renameLane).toHaveBeenCalledWith({
      laneId: 'a',
      name: 'Comercial',
    });
    expect(commands.moveLane).toHaveBeenCalledWith({
      laneId: 'b',
      direction: 'before',
    });
    expect(commands.addLane).toHaveBeenCalled();
    expect(
      (
        screen.getByRole('button', {
          name: 'Mover Vendas para a esquerda',
        }) as HTMLButtonElement
      ).disabled,
    ).toBe(true);
  });

  it('avisa nome de raia vazio ou repetido', () => {
    render(
      <LanesEditor
        lanes={[
          { id: 'a', name: 'Vendas', width: LANE_WIDTH },
          { id: 'b', name: 'vendas', width: LANE_WIDTH },
          { id: 'c', name: ' ', width: LANE_WIDTH },
        ]}
        commands={commandsMock()}
      />,
    );

    expect(screen.getByText('Já existe uma raia com este nome.')).toBeTruthy();
    expect(screen.getByText('Dê um nome à raia.')).toBeTruthy();
  });

  it('muda a largura da raia quando o valor digitado é válido', () => {
    const commands = commandsMock();
    render(
      <LanesEditor
        lanes={[{ id: 'a', name: 'Vendas', width: LANE_WIDTH }]}
        commands={commands}
      />,
    );
    const width = screen.getByLabelText(
      'Largura da raia 1, em pixels',
    ) as HTMLInputElement;

    expect(width.value).toBe(String(LANE_WIDTH));
    fireEvent.change(width, { target: { value: '320' } });

    expect(commands.resizeLane).toHaveBeenCalledWith({
      laneId: 'a',
      width: 320,
    });
  });

  it('segura a largura fora da faixa no campo e volta à da raia ao sair dele', () => {
    const commands = commandsMock();
    render(
      <LanesEditor
        lanes={[{ id: 'a', name: 'Vendas', width: LANE_WIDTH }]}
        commands={commands}
      />,
    );
    const width = screen.getByLabelText(
      'Largura da raia 1, em pixels',
    ) as HTMLInputElement;

    fireEvent.change(width, { target: { value: '30' } });

    expect(commands.resizeLane).not.toHaveBeenCalled();
    expect(width.value).toBe('30');
    expect(screen.getByText('De 224 a 1600.')).toBeTruthy();

    fireEvent.blur(width);
    expect(width.value).toBe(String(LANE_WIDTH));
  });

  it('explica quando ainda não há raias', () => {
    render(<LanesEditor lanes={[]} commands={commandsMock()} />);

    expect(screen.getByText(/Sem raias/)).toBeTruthy();
  });
});
