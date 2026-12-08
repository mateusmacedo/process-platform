import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import {
  boardOnScreen,
  renderServiceWorkspace,
  serviceWith,
} from './service-screen-test-kit';
import type { BoardSeed } from './store/board-service-test-kit';

const MAIN: BoardSeed = {
  id: 'b-1',
  name: 'Quadro principal',
  codePrefix: 'QD',
  columns: [
    {
      id: 'c-1',
      name: 'A fazer',
      cards: [{ id: 'x', title: 'Contrato', number: 1 }],
    },
    { id: 'c-2', name: 'Em andamento' },
  ],
};

const PEOPLE: BoardSeed = {
  id: 'b-2',
  name: 'RH',
  codePrefix: 'RH',
  columns: [
    {
      id: 'c-3',
      name: 'Triagem',
      cards: [{ id: 'y', title: 'Admissão', number: 1 }],
    },
  ],
};

function boardSelect(): HTMLSelectElement {
  return screen.getByRole('combobox', { name: 'Quadro' });
}

function openNewBoardDialog(): HTMLElement {
  fireEvent.click(screen.getByRole('button', { name: 'Novo quadro' }));
  return screen.getByRole('dialog', { name: 'Novo quadro' });
}

async function addLane(name: string): Promise<void> {
  fireEvent.click(screen.getByRole('button', { name: 'Adicionar coluna' }));
  const input = screen.getByRole('textbox', { name: 'Nome da nova coluna' });
  fireEvent.change(input, { target: { value: name } });
  fireEvent.submit(input);
  await screen.findByRole('region', { name });
}

interface AddCardParams {
  readonly laneTitle: string;
  readonly title: string;
}

function addCard({ laneTitle, title }: AddCardParams): void {
  const lane = screen.getByRole('region', { name: laneTitle });
  fireEvent.click(within(lane).getByRole('button', { name: 'Adicionar card' }));
  const input = within(lane).getByRole('textbox', {
    name: `Título do novo card em ${laneTitle}`,
  });
  fireEvent.change(input, { target: { value: title } });
  fireEvent.submit(input);
}

describe('BoardWorkspace: vários quadros no serviço', () => {
  beforeEach(() => {
    window.history.replaceState(null, '', '/quadro');
  });

  afterEach(() => localStorage.clear());

  it('abre o primeiro quadro do espaço e o põe no endereço', async () => {
    renderServiceWorkspace({ service: serviceWith(MAIN, PEOPLE) });
    await boardOnScreen();

    expect(boardSelect().value).toBe('b-1');
    await waitFor(() => expect(window.location.search).toBe('?quadro=b-1'));
    expect(screen.getByText('QD-1')).toBeTruthy();
  });

  it('cria um quadro com o prefixo sugerido e numera os cards por ele', async () => {
    renderServiceWorkspace({ service: serviceWith(MAIN) });
    await boardOnScreen();

    const dialog = openNewBoardDialog();
    fireEvent.change(within(dialog).getByLabelText('Nome do quadro'), {
      target: { value: 'Operações de TI' },
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Criar' }));

    await waitFor(() =>
      expect(
        screen.getByRole('option', { name: 'Operações de TI' }),
      ).toHaveProperty('selected', true),
    );
    await boardOnScreen();
    expect(screen.queryByText('QD-1')).toBeNull();
    await addLane('A fazer');
    addCard({ laneTitle: 'A fazer', title: 'Trocar servidor' });
    expect(await screen.findByText(/^ODT-\d+$/)).toBeTruthy();
  });

  it('troca de quadro sem misturar os cards e tira o card do endereço', async () => {
    renderServiceWorkspace({ service: serviceWith(MAIN, PEOPLE) });
    await boardOnScreen();
    fireEvent.change(boardSelect(), { target: { value: 'b-2' } });
    expect(await screen.findByText('RH-1')).toBeTruthy();
    await boardOnScreen();
    window.history.replaceState(null, '', '/quadro?quadro=b-2&card=RH-1');

    fireEvent.change(boardSelect(), { target: { value: 'b-1' } });

    expect(await screen.findByText('QD-1')).toBeTruthy();
    await boardOnScreen();
    expect(screen.queryByText('RH-1')).toBeNull();
    await waitFor(() => expect(window.location.search).toBe('?quadro=b-1'));
  });

  it('recusa nome repetido ao criar um quadro', async () => {
    renderServiceWorkspace({ service: serviceWith(MAIN) });
    await boardOnScreen();

    const dialog = openNewBoardDialog();
    fireEvent.change(within(dialog).getByLabelText('Nome do quadro'), {
      target: { value: 'quadro principal' },
    });

    expect(
      within(dialog).getByText('Já existe um quadro com este nome.'),
    ).toBeTruthy();
    expect(
      within(dialog).getByRole('button', { name: 'Criar' }),
    ).toHaveProperty('disabled', true);
  });
});
