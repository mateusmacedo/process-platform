import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { salesService, section } from './card-details-api-test-data';
import {
  boardOnScreen,
  openServiceCard,
  renderServiceWorkspace,
  serviceWith,
  WORKSPACE_ID,
} from './service-screen-test-kit';
import type { BoardSeed } from './store/board-service-test-kit';

const TYPED: BoardSeed = {
  id: 'b-1',
  name: 'Vendas',
  cardTypes: [
    {
      id: 't-1',
      name: 'Pedido',
      fields: {
        type: 'object',
        properties: {
          nota: { type: 'string', title: 'Nota fiscal' },
          urgente: { type: 'boolean', title: 'Urgente' },
        },
        required: ['nota'],
      },
    },
  ],
  columns: [
    {
      id: 'c-1',
      name: 'A fazer',
      cards: [
        {
          id: 'x',
          title: 'Notebooks',
          typeId: 't-1',
          fields: { nota: 'NF-1' },
        },
      ],
    },
  ],
};

describe('detalhes do card com a API ligada', () => {
  afterEach(() => localStorage.clear());

  it('mostra o histórico em frases, na ordem do serviço, com quem agiu', async () => {
    const service = salesService();
    service.setPageSize(1);
    service.seedActivity({
      cardId: 'x',
      entries: [
        { type: 'card.retitled.v1', body: { title: 'Contrato' }, actor: 'p-2' },
        { type: 'card.description-changed.v1' },
      ],
    });
    renderServiceWorkspace({ service });
    await boardOnScreen();
    const history = section({
      dialog: await openServiceCard('Contrato'),
      name: /Histórico/,
    });

    expect(
      within(history).getByText('Título alterado para "Contrato".'),
    ).toBeTruthy();
    expect(within(history).getByText('por Bruno,')).toBeTruthy();
    fireEvent.click(
      within(history).getByRole('button', {
        name: 'Carregar registros mais antigos',
      }),
    );

    await waitFor(() => {
      const lines = within(history).getAllByRole('listitem');
      expect(
        lines.map((line) => line.querySelector('span')?.textContent),
      ).toEqual(['Título alterado para "Contrato".', 'Descrição alterada.']);
    });
  });

  it('relaciona o card a um card de outro quadro e mostra as duas pontas', async () => {
    renderServiceWorkspace({ service: salesService() });
    await boardOnScreen();
    const relations = section({
      dialog: await openServiceCard('Contrato'),
      name: /Relações com outros quadros/,
    });

    fireEvent.change(within(relations).getByLabelText('Outro quadro'), {
      target: { value: 'b-2' },
    });
    fireEvent.change(await within(relations).findByLabelText('Card'), {
      target: { value: 'n' },
    });
    fireEvent.click(
      within(relations).getByRole('button', { name: 'Relacionar' }),
    );

    const link = await within(relations).findByRole('link', {
      name: /Notebooks/,
    });
    expect(link.textContent).toContain('Compras');
    expect(link.getAttribute('href')).toBe(
      '/quadro?quadro=b-2&card=CP-2&espaco=w-1',
    );
  });

  it('marca a etiqueta do quadro no card pelo serviço', async () => {
    const service = salesService();
    renderServiceWorkspace({ service });
    await boardOnScreen();
    const dialog = await openServiceCard('Contrato');

    fireEvent.click(within(dialog).getByRole('checkbox', { name: /Urgente/ }));

    await waitFor(() => {
      expect(service.calls.map((call) => call.method)).toContain(
        'chooseCardLabel',
      );
      expect(
        (
          within(dialog).getByRole('checkbox', {
            name: /Urgente/,
          }) as HTMLInputElement
        ).checked,
      ).toBe(true);
    });
  });

  it('oferece como responsáveis os membros do espaço', async () => {
    renderServiceWorkspace({ service: salesService() });
    await boardOnScreen();
    const dialog = await openServiceCard('Contrato');

    await waitFor(() => {
      const options = within(
        within(dialog).getByLabelText('Responsável'),
      ).getAllByRole('option');
      expect(options.map((option) => option.textContent)).toEqual([
        'Ninguém',
        'Ana',
        'Bruno',
      ]);
    });
  });

  it('mostra no card da coluna as iniciais do responsável, pelo nome do membro do espaço', async () => {
    const service = serviceWith({
      id: 'b-1',
      name: 'Vendas',
      columns: [
        {
          id: 'c-1',
          name: 'A fazer',
          cards: [{ id: 'x', title: 'Contrato', assigneeId: 'p-2' }],
        },
      ],
    });
    service.seedMembers([{ personId: 'p-2', name: 'Bruno Lima' }]);

    renderServiceWorkspace({ service });
    await boardOnScreen();

    const badge = await screen.findByTitle('Bruno Lima');
    expect(badge.textContent).toContain('BL');
    expect(within(badge).getByText('Responsável: Bruno Lima')).toBeTruthy();
  });

  it('mostra o progresso dos filhos pela contagem do serviço', async () => {
    const service = serviceWith({
      id: 'b-1',
      name: 'Vendas',
      columns: [
        {
          id: 'c-1',
          name: 'A fazer',
          cards: [
            { id: 'p', title: 'Implantação' },
            { id: 'f-2', title: 'Treinar', parentId: 'p' },
          ],
        },
        {
          id: 'c-2',
          name: 'Feito',
          cards: [{ id: 'f-1', title: 'Instalar', parentId: 'p' }],
        },
      ],
    });
    await service.board.chooseDoneColumn({
      workspaceId: WORKSPACE_ID,
      boardId: 'b-1',
      columnId: 'c-2',
      idempotencyKey: 'k-done',
    });
    service.setPageSize(1);
    renderServiceWorkspace({ service });
    await boardOnScreen();

    const children = section({
      dialog: await openServiceCard('Implantação'),
      name: /Cards filhos/,
    });

    await waitFor(() =>
      expect(within(children).getByRole('heading').textContent).toContain(
        '1 de 2 filhos concluídos',
      ),
    );
  });

  it('mostra no histórico o rótulo dos campos alterados, e não o nome interno', async () => {
    const service = serviceWith(TYPED);
    service.seedActivity({
      cardId: 'x',
      entries: [
        {
          type: 'card.fields-changed.v1',
          body: { fields: ['nota', 'urgente'] },
        },
      ],
    });
    renderServiceWorkspace({ service });
    await boardOnScreen();

    const history = section({
      dialog: await openServiceCard('Notebooks'),
      name: /Histórico/,
    });

    expect(
      await within(history).findByText(
        'Campos alterados: Nota fiscal, Urgente.',
      ),
    ).toBeTruthy();
  });

  it('mostra os campos do tipo e marca o campo que o serviço recusou', async () => {
    const service = serviceWith(TYPED);
    renderServiceWorkspace({ service });
    await boardOnScreen();
    const dialog = await openServiceCard('Notebooks');
    const fields = within(dialog).getByRole('group', {
      name: 'Campos de Pedido',
    });
    const note = within(fields).getByLabelText('Nota fiscal (obrigatório)');

    fireEvent.change(note, { target: { value: '' } });
    fireEvent.blur(note);

    expect(await within(fields).findByText('campo obrigatório')).toBeTruthy();
    expect(
      within(fields)
        .getByLabelText('Nota fiscal (obrigatório)')
        .classList.contains('is-invalid'),
    ).toBe(true);
  });

  it('tira a marca quando a pessoa grava de novo o campo recusado', async () => {
    const service = serviceWith(TYPED);
    renderServiceWorkspace({ service });
    await boardOnScreen();
    const dialog = await openServiceCard('Notebooks');
    const fields = within(dialog).getByRole('group', {
      name: 'Campos de Pedido',
    });
    const note = () =>
      within(fields).getByLabelText('Nota fiscal (obrigatório)');
    fireEvent.change(note(), { target: { value: '' } });
    fireEvent.blur(note());
    await within(fields).findByText('campo obrigatório');

    fireEvent.change(note(), { target: { value: 'NF-9' } });
    fireEvent.blur(note());
    await waitFor(() =>
      expect(within(fields).queryByText('campo obrigatório')).toBeNull(),
    );
    fireEvent.click(within(fields).getByRole('checkbox', { name: 'Urgente' }));

    await waitFor(() => {
      expect(within(fields).queryByText('campo obrigatório')).toBeNull();
      expect((note() as HTMLInputElement).value).toBe('NF-9');
      expect(
        (
          within(fields).getByRole('checkbox', {
            name: 'Urgente',
          }) as HTMLInputElement
        ).checked,
      ).toBe(true);
    });
  });
});
