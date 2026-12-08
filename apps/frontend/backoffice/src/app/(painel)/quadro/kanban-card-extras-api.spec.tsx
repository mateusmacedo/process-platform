import { fireEvent, waitFor, within } from '@testing-library/react';

import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import { salesService, section } from './card-details-api-test-data';
import {
  boardOnScreen,
  openServiceCard,
  renderServiceWorkspace,
} from './service-screen-test-kit';

describe('comentários e anexos do card com a API ligada', () => {
  afterEach(() => localStorage.clear());

  it('mostra os comentários com o nome de quem escreveu e "Excluir" só no próprio', async () => {
    renderServiceWorkspace({ service: salesService() });
    await boardOnScreen();

    const comments = section({
      dialog: await openServiceCard('Contrato'),
      name: /Comentários/,
    });

    expect(within(comments).getByText('Bruno')).toBeTruthy();
    expect(within(comments).getByText('Revisar a cláusula 3')).toBeTruthy();
    expect(
      within(comments).getByRole('button', {
        name: 'Excluir o comentário de Ana',
      }),
    ).toBeTruthy();
    expect(
      within(comments).queryByRole('button', {
        name: 'Excluir o comentário de Bruno',
      }),
    ).toBeNull();
  });

  it('relê os comentários depois de comentar e de excluir', async () => {
    renderServiceWorkspace({ service: salesService() });
    await boardOnScreen();
    const comments = section({
      dialog: await openServiceCard('Contrato'),
      name: /Comentários/,
    });

    fireEvent.change(within(comments).getByLabelText('Novo comentário'), {
      target: { value: 'Assinado' },
    });
    fireEvent.click(within(comments).getByRole('button', { name: 'Comentar' }));
    await waitFor(() => {
      expect(within(comments).getByText('Assinado')).toBeTruthy();
      expect(within(comments).getByRole('heading').textContent).toBe(
        'Comentários (3)',
      );
    });
    fireEvent.click(
      within(comments).getAllByRole('button', {
        name: 'Excluir o comentário de Ana',
      })[0],
    );

    await waitFor(() => {
      expect(within(comments).getByText('Assinado')).toBeTruthy();
      expect(within(comments).queryByText('Feito')).toBeNull();
      expect(within(comments).getByRole('heading').textContent).toBe(
        'Comentários (2)',
      );
    });
  });

  it('lê os comentários aos poucos e tenta de novo depois da falha', async () => {
    const service = salesService();
    service.setPageSize(1);
    service.failNext({
      method: 'listComments',
      failure: {
        kind: 'server',
        status: 502,
        code: 'board_unavailable',
      },
    });
    renderServiceWorkspace({ service });
    await boardOnScreen();
    const comments = section({
      dialog: await openServiceCard('Contrato'),
      name: /Comentários/,
    });

    expect((await within(comments).findByRole('alert')).textContent).toContain(
      BOARD_ERROR_MESSAGES.board_unavailable,
    );
    fireEvent.click(
      within(comments).getByRole('button', {
        name: 'Ler os comentários de novo',
      }),
    );
    await waitFor(() =>
      expect(within(comments).getByRole('heading').textContent).toBe(
        'Comentários (1+)',
      ),
    );
    service.failNext({
      method: 'listComments',
      failure: {
        kind: 'server',
        status: 502,
        code: 'board_unavailable',
      },
    });
    fireEvent.click(
      within(comments).getByRole('button', {
        name: 'Carregar mais comentários',
      }),
    );
    await waitFor(() =>
      expect(within(comments).getByRole('alert').textContent).toBe(
        BOARD_ERROR_MESSAGES.board_unavailable,
      ),
    );
    fireEvent.click(
      within(comments).getByRole('button', {
        name: 'Carregar mais comentários',
      }),
    );

    await waitFor(() => {
      expect(within(comments).getByText('Feito')).toBeTruthy();
      expect(
        within(comments).queryByRole('button', {
          name: 'Carregar mais comentários',
        }),
      ).toBeNull();
    });
  });

  it('baixa o arquivo anexado com o nome dele e abre o link pela url', async () => {
    const createObjectURL = vi.fn(() => 'blob:anexo');
    const original = URL.createObjectURL;
    URL.createObjectURL = createObjectURL;
    const click = vi
      .spyOn(HTMLAnchorElement.prototype, 'click')
      .mockImplementation(() => undefined);
    renderServiceWorkspace({ service: salesService() });
    await boardOnScreen();
    const attachments = section({
      dialog: await openServiceCard('Contrato'),
      name: /Anexos/,
    });

    fireEvent.click(
      within(attachments).getByRole('button', { name: 'Baixar proposta.txt' }),
    );

    await waitFor(() => {
      expect(createObjectURL).toHaveBeenCalledTimes(1);
      expect(click).toHaveBeenCalledTimes(1);
    });
    expect(
      within(attachments)
        .getByRole('link', { name: 'Pasta' })
        .getAttribute('href'),
    ).toBe('https://exemplo.com/pasta');
    click.mockRestore();
    URL.createObjectURL = original;
  });

  it('recusa o arquivo acima de 500 KB com o texto do 413 e mostra a falha do download', async () => {
    const service = salesService();
    service.failNext({
      method: 'downloadAttachment',
      failure: {
        kind: 'server',
        status: 502,
        code: 'board_unavailable',
      },
    });
    renderServiceWorkspace({ service });
    await boardOnScreen();
    const attachments = section({
      dialog: await openServiceCard('Contrato'),
      name: /Anexos/,
    });
    const big = new File(['x'.repeat(512_001)], 'grande.pdf');

    fireEvent.change(within(attachments).getByLabelText('Anexar arquivo'), {
      target: { files: [big] },
    });
    fireEvent.click(
      within(attachments).getByRole('button', { name: 'Baixar proposta.txt' }),
    );

    await waitFor(() => {
      expect(
        within(attachments).getByText(
          BOARD_ERROR_MESSAGES.attachment_too_large,
        ),
      ).toBeTruthy();
      expect(
        within(attachments).getByText(BOARD_ERROR_MESSAGES.board_unavailable),
      ).toBeTruthy();
      expect(within(attachments).getByText('Até 500 KB.')).toBeTruthy();
    });
  });

  it('relê os anexos depois de remover um', async () => {
    renderServiceWorkspace({ service: salesService() });
    await boardOnScreen();
    const attachments = section({
      dialog: await openServiceCard('Contrato'),
      name: /Anexos/,
    });

    fireEvent.click(
      within(attachments).getByRole('button', {
        name: 'Remover o anexo Pasta',
      }),
    );

    await waitFor(() => {
      expect(
        within(attachments).queryByRole('link', { name: 'Pasta' }),
      ).toBeNull();
      expect(within(attachments).getByRole('heading').textContent).toBe(
        'Anexos (1)',
      );
    });
  });
});
