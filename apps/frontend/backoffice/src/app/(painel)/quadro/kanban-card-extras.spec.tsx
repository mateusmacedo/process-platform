import { fireEvent, within } from '@testing-library/react';

import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import {
  cardItem,
  detailsPanel,
  openCard,
  renderBoard,
} from './board-screen-test-kit';
import { MAX_ATTACHMENT_BYTES } from './model/attachments';
import type { Board, BoardLane } from './model/board';
import { createBoard } from './model/board-state';
import { settle } from './service-screen-test-kit';
import { CURRENT_PERSON_ID } from './store/board-service-test-kit';

const lanes: readonly BoardLane[] = [
  {
    id: 'todo',
    title: 'A fazer',
    cards: [
      { id: 'p', title: 'Pai' },
      { id: 'a', title: 'Filho A', parentId: 'p' },
    ],
  },
  {
    id: 'done',
    title: 'Concluído',
    cards: [{ id: 'b', title: 'Filho B', parentId: 'p' }],
  },
];

function familyBoard(): Board {
  return createBoard({ lanes });
}

async function openAndSettle(title: string): Promise<void> {
  openCard(title);
  await settle();
}

async function moveOpenCardTo(laneId: string): Promise<void> {
  fireEvent.change(within(detailsPanel()).getByLabelText('Coluna'), {
    target: { value: laneId },
  });
  await settle();
}

describe('ServiceKanbanBoard: coluna de conclusão e responsável', () => {
  afterEach(() => localStorage.clear());

  it('mostra no pai quantos filhos estão na coluna de conclusão', async () => {
    await renderBoard(
      createBoard({ lanes, config: { keyPrefix: 'QD', doneLaneId: 'done' } }),
    );

    expect(
      within(cardItem('Pai')).getByText('1 de 2 filhos concluídos'),
    ).toBeTruthy();
    await openAndSettle('Pai');
    expect(
      within(detailsPanel()).getByText('(1 de 2 filhos concluídos)'),
    ).toBeTruthy();

    await moveOpenCardTo('done');
    await openAndSettle('Filho A');
    await moveOpenCardTo('done');
    expect(
      within(cardItem('Pai')).getByText('2 de 2 filhos concluídos'),
    ).toBeTruthy();
  });

  it('avisa que ninguém pode ser responsável no quadro sem pessoas', async () => {
    await renderBoard(familyBoard());
    await openAndSettle('Filho A');

    expect(
      within(detailsPanel()).getByText(
        'Nenhuma pessoa pode ser responsável neste quadro.',
      ),
    ).toBeTruthy();
  });

  it('define o responsável do card entre as pessoas do quadro', async () => {
    await renderBoard(
      createBoard({
        lanes,
        config: {
          keyPrefix: 'QD',
          people: [
            { id: 'person-1', name: 'Ana Souza' },
            { id: 'person-2', name: 'Bruno' },
          ],
        },
      }),
    );
    await openAndSettle('Filho A');
    const assignee = within(detailsPanel()).getByLabelText('Responsável');
    expect(
      within(assignee)
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual(['Ninguém', 'Ana Souza', 'Bruno']);

    fireEvent.change(assignee, { target: { value: 'person-1' } });
    await settle();

    expect(
      within(cardItem('Filho A')).getByText('Responsável: Ana Souza'),
    ).toBeTruthy();
    expect(within(cardItem('Filho A')).getByText('AS')).toBeTruthy();
  });
});

describe('ServiceKanbanBoard: comentários e anexos', () => {
  afterEach(() => localStorage.clear());

  it('comenta com o nome de quem está usando e exclui o comentário', async () => {
    await renderBoard(familyBoard(), {
      members: [{ personId: CURRENT_PERSON_ID, name: 'Ana' }],
    });
    await openAndSettle('Filho A');
    const box = within(detailsPanel()).getByRole('textbox', {
      name: 'Novo comentário',
    });
    const send = within(detailsPanel()).getByRole('button', {
      name: 'Comentar',
    });
    expect(send).toHaveProperty('disabled', true);

    fireEvent.change(box, { target: { value: 'Primeira linha\nsegunda' } });
    fireEvent.click(send);
    await settle();

    const section = within(detailsPanel()).getByRole('region', {
      name: 'Comentários (1)',
    });
    expect(within(section).getByText('Ana')).toBeTruthy();
    expect(within(section).getByText(/Primeira linha/)).toBeTruthy();

    fireEvent.change(box, { target: { value: 'Pelo atalho' } });
    fireEvent.keyDown(box, { key: 'Enter', ctrlKey: true });
    await settle();
    expect(
      within(detailsPanel()).getByRole('region', { name: 'Comentários (2)' }),
    ).toBeTruthy();

    fireEvent.click(
      within(detailsPanel()).getAllByRole('button', {
        name: 'Excluir o comentário de Ana',
      })[0] as HTMLElement,
    );
    await settle();
    expect(
      within(detailsPanel()).getByRole('region', { name: 'Comentários (1)' }),
    ).toBeTruthy();
  });

  it('anexa link e arquivo pequeno, recusa o grande e remove', async () => {
    await renderBoard(familyBoard());
    await openAndSettle('Filho A');
    const link = within(detailsPanel()).getByRole('textbox', {
      name: 'Endereço do link',
    });
    const attach = within(detailsPanel()).getByRole('button', {
      name: 'Anexar link',
    });

    fireEvent.change(link, { target: { value: 'nada' } });
    expect(attach).toHaveProperty('disabled', true);
    fireEvent.change(link, { target: { value: 'https://exemplo.com/doc' } });
    fireEvent.change(
      within(detailsPanel()).getByRole('textbox', {
        name: 'Nome do link (opcional)',
      }),
      { target: { value: 'Contrato' } },
    );
    fireEvent.click(attach);
    await settle();

    const anchor = within(detailsPanel()).getByRole('link', {
      name: 'Contrato',
    });
    expect(anchor.getAttribute('href')).toBe('https://exemplo.com/doc');

    const input = within(detailsPanel()).getByLabelText('Anexar arquivo');
    const big = new File(['x'], 'grande.pdf');
    Object.defineProperty(big, 'size', { value: MAX_ATTACHMENT_BYTES + 1 });
    fireEvent.change(input, { target: { files: [big] } });
    await settle();
    expect((await within(detailsPanel()).findByRole('alert')).textContent).toBe(
      BOARD_ERROR_MESSAGES.attachment_too_large,
    );

    fireEvent.change(input, {
      target: {
        files: [new File(['olá'], 'nota.txt', { type: 'text/plain' })],
      },
    });
    await settle();
    expect(
      within(detailsPanel()).getByRole('button', { name: 'Baixar nota.txt' }),
    ).toBeTruthy();
    expect(within(detailsPanel()).queryByRole('alert')).toBeNull();

    fireEvent.click(
      within(detailsPanel()).getByRole('button', {
        name: 'Remover o anexo Contrato',
      }),
    );
    await settle();
    expect(
      within(detailsPanel()).queryByRole('link', { name: 'Contrato' }),
    ).toBeNull();
  });
});
