import { render, screen } from '@testing-library/react';

import { KanbanCardMeta } from './kanban-card-meta';

describe('KanbanCardMeta', () => {
  it('mostra o tipo do card, com o nome do campo para o leitor de tela', () => {
    const { container } = render(
      <KanbanCardMeta
        card={{ id: 'x', title: 'Notebooks', typeId: 'order' }}
        cardType={{ id: 'order', name: 'Pedido', color: 'primary' }}
        labels={[]}
        childCount={0}
        today={undefined}
      />,
    );

    expect(container.textContent).toBe('Tipo: Pedido');
    expect(screen.getByText('Tipo:').className).toBe('visually-hidden');
  });

  it('não mostra selo do tipo padrão', () => {
    const { container } = render(
      <KanbanCardMeta
        card={{ id: 'x', title: 'Notebooks' }}
        labels={[]}
        childCount={0}
        today={undefined}
      />,
    );

    expect(container.textContent).toBe('');
  });

  it('conta os anexos pelo total que o serviço informa', () => {
    render(
      <KanbanCardMeta
        card={{ id: 'x', title: 'Notebooks', attachmentCount: 2 }}
        labels={[]}
        childCount={0}
        today={undefined}
      />,
    );

    expect(screen.getByText('2 anexos')).toBeTruthy();
  });
});
