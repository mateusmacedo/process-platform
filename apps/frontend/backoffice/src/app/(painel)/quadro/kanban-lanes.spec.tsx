import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { announcement, renderBoard } from './board-screen-test-kit';
import {
  cardTitles,
  lane,
  laneHeading,
  laneNames,
  lanesBoard,
  lanesWithout,
  openLaneMenu,
} from './lane-screen-test-kit';
import { settle } from './service-screen-test-kit';

describe('ServiceKanbanBoard: colunas', () => {
  afterEach(() => localStorage.clear());

  it('renomeia a coluna pelo menu e devolve o foco ao título', async () => {
    await renderBoard(lanesBoard());
    openLaneMenu({ laneName: 'Em andamento', item: 'Renomear' });

    const input = screen.getByRole('textbox', { name: 'Nome da coluna' });
    expect(document.activeElement).toBe(input);
    fireEvent.change(input, { target: { value: '  Fazendo  ' } });
    await settle();
    fireEvent.keyDown(input, { key: 'Enter' });
    await settle();

    expect(laneNames()).toEqual(['A fazer', 'Fazendo', 'Concluído']);
    expect(document.activeElement).toBe(laneHeading('Fazendo'));
  });

  it('cancela com Esc, salva ao sair do campo e ignora nome vazio', async () => {
    await renderBoard(lanesBoard());

    openLaneMenu({ laneName: 'A fazer', item: 'Renomear' });
    let input = screen.getByRole('textbox', { name: 'Nome da coluna' });
    fireEvent.change(input, { target: { value: 'Descartado' } });
    await settle();
    fireEvent.keyDown(input, { key: 'Escape' });
    await settle();
    fireEvent.blur(input);
    expect(laneNames()[0]).toBe('A fazer');

    openLaneMenu({ laneName: 'A fazer', item: 'Renomear' });
    input = screen.getByRole('textbox', { name: 'Nome da coluna' });
    fireEvent.change(input, { target: { value: 'Backlog' } });
    await settle();
    fireEvent.keyDown(input, { key: 'a' });
    await settle();
    fireEvent.blur(input);
    await settle();
    expect(laneNames()[0]).toBe('Backlog');

    openLaneMenu({ laneName: 'Backlog', item: 'Renomear' });
    input = screen.getByRole('textbox', { name: 'Nome da coluna' });
    fireEvent.change(input, { target: { value: '   ' } });
    await settle();
    fireEvent.keyDown(input, { key: 'Enter' });
    await settle();
    expect(laneNames()[0]).toBe('Backlog');
  });

  it('cria a coluna no fim do quadro e anuncia', async () => {
    await renderBoard(lanesBoard());
    fireEvent.click(screen.getByRole('button', { name: 'Adicionar coluna' }));
    await settle();
    const input = screen.getByRole('textbox', { name: 'Nome da nova coluna' });
    fireEvent.change(input, { target: { value: 'Revisão' } });
    await settle();
    fireEvent.submit(input);
    await settle();

    expect(laneNames()).toEqual([
      'A fazer',
      'Em andamento',
      'Concluído',
      'Revisão',
    ]);
    expect(announcement()).toBe('Coluna Revisão criada.');
    expect(document.activeElement).toBe(
      screen.getByRole('button', { name: 'Adicionar coluna' }),
    );
  });

  it('cria cards no pé da coluna, um atrás do outro', async () => {
    await renderBoard(lanesBoard());
    fireEvent.click(
      within(lane('Concluído')).getByRole('button', {
        name: 'Adicionar card',
      }),
    );
    await settle();
    const input = screen.getByRole('textbox', {
      name: 'Título do novo card em Concluído',
    });
    fireEvent.change(input, { target: { value: 'Novo 1' } });
    await settle();
    fireEvent.submit(input);
    await settle();
    fireEvent.change(input, { target: { value: 'Novo 2' } });
    await settle();
    fireEvent.submit(input);
    await settle();

    expect(cardTitles('Concluído')).toEqual(['Novo 1', 'Novo 2']);
    expect(announcement()).toBe('Card Novo 2 criado em Concluído.');
    expect(document.activeElement).toBe(input);
  });

  it('exclui a coluna vazia e leva o foco à coluna vizinha', async () => {
    await renderBoard(lanesBoard());

    openLaneMenu({ laneName: 'Concluído', item: 'Excluir coluna' });
    expect(
      await screen.findByText('A coluna está vazia e sai do quadro.'),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Excluir' }));
    await settle();
    expect(laneNames()).toEqual(['A fazer', 'Em andamento']);
    expect(announcement()).toBe('Coluna Concluído excluída.');
    await waitFor(() =>
      expect(document.activeElement).toBe(laneHeading('Em andamento')),
    );
  });

  it('exclui a coluna com cards levando-os ao destino, e não exclui a última', async () => {
    await renderBoard(lanesBoard(lanesWithout('done')));

    openLaneMenu({ laneName: 'A fazer', item: 'Excluir coluna' });
    expect(
      await screen.findByText(
        'Os 2 cards desta coluna vão para o fim da coluna escolhida.',
      ),
    ).toBeTruthy();
    expect(
      (
        screen.getByRole('combobox', {
          name: 'Mover os cards para',
        }) as HTMLInputElement
      ).value,
    ).toBe('doing');
    fireEvent.click(screen.getByRole('button', { name: 'Excluir' }));
    await settle();

    expect(laneNames()).toEqual(['Em andamento']);
    expect(cardTitles('Em andamento')).toEqual(['Item C', 'Item A', 'Item B']);
    await waitFor(() =>
      expect(screen.queryByRole('button', { name: 'Excluir' })).toBeNull(),
    );

    fireEvent.click(
      screen.getByRole('button', { name: 'Ações da coluna Em andamento' }),
    );
    await settle();
    expect(
      (
        within(lane('Em andamento')).getByRole('button', {
          name: 'Excluir coluna',
        }) as HTMLButtonElement
      ).disabled,
    ).toBe(true);
  });

  it('escolhe outro destino para os cards da coluna excluída', async () => {
    await renderBoard(lanesBoard());
    openLaneMenu({ laneName: 'Em andamento', item: 'Excluir coluna' });
    expect(
      await screen.findByText(
        'O card desta coluna vai para o fim da coluna escolhida.',
      ),
    ).toBeTruthy();
    fireEvent.change(
      screen.getByRole('combobox', { name: 'Mover os cards para' }),
      { target: { value: 'done' } },
    );
    await settle();
    fireEvent.click(screen.getByRole('button', { name: 'Excluir' }));
    await settle();

    expect(cardTitles('Concluído')).toEqual(['Item C']);
    await waitFor(() =>
      expect(document.activeElement).toBe(laneHeading('Concluído')),
    );
  });
});
