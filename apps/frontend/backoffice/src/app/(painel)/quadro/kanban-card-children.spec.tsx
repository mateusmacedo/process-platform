import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import {
  announcement,
  cardItem,
  detailsPanel,
  openCard,
  renderBoard,
} from './board-screen-test-kit';
import { openLaneMenu } from './lane-screen-test-kit';
import type { Board } from './model/board';
import { processBoard } from './model/process-test-data';
import { readingsDone } from './service-screen-test-kit';
import type {
  FakeBoardService,
  SimulatedFailure,
} from './store/board-service-test-kit';

/** Projeto > Fase > (Tarefa, Ajuste); Avulso não tem pai nem filho. */
function board(): Board {
  return processBoard({
    todo: [
      { id: 'projeto', title: 'Projeto' },
      { id: 'fase', title: 'Fase', parentId: 'projeto' },
      { id: 'tarefa', title: 'Tarefa', parentId: 'fase' },
      { id: 'avulso', title: 'Avulso' },
    ],
    doing: [{ id: 'ajuste', title: 'Ajuste', parentId: 'fase' }],
  });
}

function titleField(): HTMLInputElement {
  return within(detailsPanel()).getByLabelText('Título') as HTMLInputElement;
}

async function openDetailsOf(title: string): Promise<void> {
  openCard(title);
  await waitFor(() => expect(titleField().value).toBe(title));
  await readingsDone();
}

const LOCKED_REFUSAL: SimulatedFailure = {
  kind: 'conflict',
  status: 409,
  code: 'column_locked',
};

/** Trava "A fazer" pelo menu; quem recusa o card que entraria nela é o serviço, com `409 column_locked`. */
async function lockTodoLane(service: FakeBoardService): Promise<void> {
  openLaneMenu({ laneName: 'A fazer', item: 'Bloquear coluna' });
  await waitFor(() =>
    expect(service.calls.map((call) => call.method)).toContain('lockColumn'),
  );
}

describe('ServiceKanbanBoard: item de checklist que vira card filho', () => {
  afterEach(() => localStorage.clear());

  async function addChecklistItem(text: string): Promise<void> {
    const panel = within(detailsPanel());
    fireEvent.click(panel.getByRole('button', { name: 'Adicionar item' }));
    const input = panel.getByRole('textbox', {
      name: 'Texto do novo item do checklist',
    });
    fireEvent.change(input, { target: { value: text } });
    fireEvent.submit(input);
    await panel.findByLabelText(text);
  }

  function convert(text: string): void {
    fireEvent.click(
      within(detailsPanel()).getByRole('button', {
        name: `Converter o item ${text} em card filho`,
      }),
    );
  }

  it('cria o card filho com o texto do item, tira o item do checklist e anuncia', async () => {
    await renderBoard({ board: board() });
    await openDetailsOf('Avulso');
    await addChecklistItem('Detalhar');

    convert('Detalhar');

    const panel = within(detailsPanel());
    await waitFor(() => {
      expect(panel.queryByLabelText('Detalhar')).toBeNull();
      expect(panel.getByRole('button', { name: 'Detalhar' })).toBeTruthy();
      expect(
        within(cardItem('Detalhar')).getByText('Filho de Avulso'),
      ).toBeTruthy();
      expect(announcement()).toBe('Item Detalhar convertido em card filho.');
      expect(document.activeElement).toBe(
        panel.getByRole('heading', { name: 'Checklist' }),
      );
    });
  });

  it('avisa o motivo quando o serviço recusa o filho na coluna bloqueada e mantém o item', async () => {
    const service = await renderBoard({ board: board() });
    await openDetailsOf('Avulso');
    await addChecklistItem('Detalhar');
    await lockTodoLane(service);
    service.failNext({
      method: 'convertChecklistItem',
      failure: LOCKED_REFUSAL,
    });

    convert('Detalhar');

    expect(
      await screen.findByText(BOARD_ERROR_MESSAGES.column_locked),
    ).toBeTruthy();
    expect(within(detailsPanel()).getByLabelText('Detalhar')).toBeTruthy();
  });
});

describe('ServiceKanbanBoard: duplicar com filhos', () => {
  afterEach(() => localStorage.clear());

  it('copia o card com todos os descendentes, abre a cópia e anuncia', async () => {
    await renderBoard({ board: board() });
    await openDetailsOf('Fase');

    fireEvent.click(
      within(detailsPanel()).getByRole('button', {
        name: 'Duplicar com filhos',
      }),
    );

    await waitFor(() => {
      expect(titleField().value).toBe('Fase (cópia)');
      expect(announcement()).toBe('Card Fase duplicado com os filhos.');
      expect(
        screen.getAllByRole('heading', { level: 3, name: 'Tarefa' }),
      ).toHaveLength(2);
      expect(
        screen.getAllByRole('heading', { level: 3, name: 'Ajuste' }),
      ).toHaveLength(2);
      const children = within(detailsPanel()).getByRole('region', {
        name: /Cards filhos/,
      });
      expect(
        within(children).getByRole('button', { name: 'Tarefa' }),
      ).toBeTruthy();
    });
  });

  it('não oferece a ação no card sem filhos', async () => {
    await renderBoard({ board: board() });
    await openDetailsOf('Avulso');

    expect(
      within(detailsPanel()).queryByRole('button', {
        name: 'Duplicar com filhos',
      }),
    ).toBeNull();
    expect(
      within(detailsPanel()).getByRole('button', { name: 'Duplicar card' }),
    ).toBeTruthy();
  });

  it('avisa o motivo e mantém o card aberto quando o serviço recusa a cópia', async () => {
    const service = await renderBoard({ board: board() });
    await openDetailsOf('Fase');
    await lockTodoLane(service);
    service.failNext({ method: 'copyCard', failure: LOCKED_REFUSAL });

    fireEvent.click(
      within(detailsPanel()).getByRole('button', {
        name: 'Duplicar com filhos',
      }),
    );

    await waitFor(() =>
      expect(screen.getByRole('alert').textContent).toContain(
        BOARD_ERROR_MESSAGES.column_locked,
      ),
    );
    expect(titleField().value).toBe('Fase');
    expect(
      screen.getAllByRole('heading', { level: 3, name: 'Tarefa' }),
    ).toHaveLength(1);
  });
});
