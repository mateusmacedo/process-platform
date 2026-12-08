import { fireEvent, screen, waitFor } from '@testing-library/react';

import { announcement, renderBoard } from './board-screen-test-kit';
import { fakeDataTransfer, fireDrag } from './drag-test-utils';
import { lane, laneNames, lanesBoard } from './lane-screen-test-kit';

/** Cada coluna ocupa 100px de largura, uma ao lado da outra. */
function layOutLanes() {
  for (const section of document.querySelectorAll<HTMLElement>(
    '[data-lane-index]',
  )) {
    const left = Number(section.dataset.laneIndex) * 100;
    section.getBoundingClientRect = () =>
      ({ left, width: 100, top: 0, height: 300 }) as DOMRect;
  }
}

/** A coluna mostra a marca visual do estado dado; o estado do arraste não tem papel nem rótulo para o leitor de tela. */
interface HasLaneMarkParams {
  readonly laneName: string;
  readonly mark: string;
}

function hasLaneMark({ laneName, mark }: HasLaneMarkParams): boolean {
  return lane(laneName).classList.contains(`kanban-lane--${mark}`);
}

function laneHandle(laneName: string): HTMLElement {
  return screen.getByRole('button', { name: `Mover a coluna ${laneName}` });
}

describe('ServiceKanbanBoard: mover colunas', () => {
  afterEach(() => localStorage.clear());

  it('move a coluna pelo teclado e desfaz com Esc', async () => {
    await renderBoard({ board: lanesBoard() });
    const handle = laneHandle('Concluído');

    fireEvent.click(handle);
    expect(handle.getAttribute('aria-pressed')).toBe('true');
    expect(announcement()).toBe('Coluna Concluído pega: posição 3 de 3.');

    fireEvent.keyDown(handle, { key: 'ArrowLeft' });
    fireEvent.keyDown(handle, { key: 'ArrowUp' });
    await waitFor(() => {
      expect(laneNames()).toEqual(['A fazer', 'Concluído', 'Em andamento']);
      expect(document.activeElement).toBe(handle);
      expect(announcement()).toBe('Coluna Concluído: posição 2 de 3.');
    });

    fireEvent.keyDown(handle, { key: 'Escape' });
    await waitFor(() => {
      expect(laneNames()).toEqual(['A fazer', 'Em andamento', 'Concluído']);
      expect(announcement()).toBe(
        'Movimento cancelado. Coluna Concluído voltou para a posição 3 de 3.',
      );
    });

    fireEvent.click(handle);
    fireEvent.keyDown(handle, { key: 'ArrowLeft' });
    fireEvent.click(handle);
    await waitFor(() => {
      expect(announcement()).toBe('Coluna Concluído solta: posição 2 de 3.');
      expect(handle.getAttribute('aria-pressed')).toBe('false');
      expect(laneNames()).toEqual(['A fazer', 'Concluído', 'Em andamento']);
    });
  });

  it('arrasta a coluna pela alça e mostra a linha só onde o drop muda o quadro', async () => {
    await renderBoard({ board: lanesBoard() });
    layOutLanes();
    const handle = laneHandle('A fazer');
    const board = lane('A fazer').parentElement as HTMLElement;

    const transfer = fakeDataTransfer();
    fireDrag({ kind: 'dragStart', element: handle, dataTransfer: transfer });
    expect(transfer.setDragImage).toHaveBeenCalledWith(lane('A fazer'), 24, 24);
    expect(hasLaneMark({ laneName: 'A fazer', mark: 'dragging' })).toBe(true);

    fireDrag({ kind: 'dragOver', element: lane('A fazer'), clientX: 10 });
    expect(hasLaneMark({ laneName: 'A fazer', mark: 'drop-before' })).toBe(
      false,
    );
    expect(hasLaneMark({ laneName: 'A fazer', mark: 'drop-after' })).toBe(
      false,
    );

    fireDrag({ kind: 'dragOver', element: lane('Concluído'), clientX: 280 });
    expect(hasLaneMark({ laneName: 'Concluído', mark: 'drop-after' })).toBe(
      true,
    );

    fireDrag({
      kind: 'dragLeave',
      element: board,
      relatedTarget: lane('Concluído'),
    });
    expect(hasLaneMark({ laneName: 'Concluído', mark: 'drop-after' })).toBe(
      true,
    );
    fireDrag({
      kind: 'dragLeave',
      element: board,
      relatedTarget: document.body,
    });
    expect(hasLaneMark({ laneName: 'Concluído', mark: 'drop-after' })).toBe(
      false,
    );

    fireDrag({ kind: 'dragOver', element: lane('Concluído'), clientX: 220 });
    expect(hasLaneMark({ laneName: 'Concluído', mark: 'drop-before' })).toBe(
      true,
    );
    fireDrag({ kind: 'drop', element: lane('Concluído'), clientX: 220 });

    await waitFor(() => {
      expect(laneNames()).toEqual(['Em andamento', 'A fazer', 'Concluído']);
      expect(announcement()).toBe('Coluna A fazer solta: posição 2 de 3.');
      expect(hasLaneMark({ laneName: 'A fazer', mark: 'dragging' })).toBe(
        false,
      );
    });
  });

  it('ignora drop no mesmo lugar e arraste que não é de coluna', async () => {
    const service = await renderBoard({ board: lanesBoard() });
    layOutLanes();
    const board = lane('A fazer').parentElement as HTMLElement;

    fireDrag({ kind: 'dragOver', element: board, clientX: 150 });
    fireDrag({ kind: 'drop', element: board, clientX: 150 });
    expect(laneNames()).toEqual(['A fazer', 'Em andamento', 'Concluído']);

    fireDrag({ kind: 'dragStart', element: laneHandle('Em andamento') });
    fireDrag({ kind: 'drop', element: board, clientX: 150 });
    expect(laneNames()).toEqual(['A fazer', 'Em andamento', 'Concluído']);

    fireDrag({ kind: 'dragStart', element: laneHandle('Em andamento') });
    fireDrag({ kind: 'dragEnd', element: laneHandle('Em andamento') });
    expect(hasLaneMark({ laneName: 'Em andamento', mark: 'dragging' })).toBe(
      false,
    );
    expect(service.calls.map((call) => call.method)).not.toContain(
      'moveColumn',
    );
  });
});
