import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import {
  boardOnScreen,
  openServiceCard,
  renderServiceWorkspace,
  serviceWith,
} from './service-screen-test-kit';
import type {
  BoardSeed,
  FakeBoardService,
} from './store/board-service-test-kit';

const SALES: BoardSeed = {
  id: 'b-1',
  name: 'Vendas',
  codePrefix: 'VD',
  columns: [
    {
      id: 'c-1',
      name: 'A fazer',
      cards: [
        { id: 'x', title: 'Contrato' },
        { id: 'y', title: 'Proposta' },
      ],
    },
  ],
};

function archiveLane(): HTMLElement {
  return screen.getByRole('region', { name: 'Arquivados' });
}

function archiveButton(): HTMLElement {
  return screen.getByRole('button', { name: /^Arquivados \(/ });
}

function archiveReads(service: FakeBoardService): number {
  return service.calls.filter((call) => call.method === 'listArchive').length;
}

interface ArchiveParams {
  readonly service: FakeBoardService;
  readonly title: string;
}

/** Arquiva o card pelo painel e espera o serviço reler o arquivo, que é o que a resposta do arquivamento deixa velho. */
async function archive({ service, title }: ArchiveParams): Promise<void> {
  const dialog = await openServiceCard(title);
  const readsBefore = archiveReads(service);
  fireEvent.click(
    within(dialog).getByRole('button', { name: 'Arquivar card' }),
  );
  await waitFor(() => {
    expect(archiveReads(service)).toBeGreaterThan(readsBefore);
  });
}

describe('arquivo do quadro com a API ligada', () => {
  afterEach(() => localStorage.clear());

  it('lê o arquivo do serviço e o relê depois de arquivar', async () => {
    const service = serviceWith(SALES);
    renderServiceWorkspace({ service });
    await boardOnScreen();
    expect(archiveButton().textContent).toBe('Arquivados (0)');

    await archive({ service, title: 'Contrato' });

    await waitFor(() => {
      expect(
        within(archiveLane()).getByRole('button', {
          name: 'Ver Contrato, arquivado',
        }),
      ).toBeTruthy();
      expect(archiveButton().textContent).toBe('Arquivados (1)');
    });
  });

  it('restaura pelo arquivo e tira o card dele', async () => {
    const service = serviceWith(SALES);
    renderServiceWorkspace({ service });
    await boardOnScreen();
    await archive({ service, title: 'Contrato' });

    fireEvent.click(archiveButton());
    const dialog = screen.getByRole('dialog', { name: 'Cards arquivados' });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Restaurar Contrato' }),
    );

    await waitFor(() => {
      expect(within(dialog).getByText('Nenhum card arquivado.')).toBeTruthy();
      expect(
        within(screen.getByRole('region', { name: 'A fazer' })).getByRole(
          'button',
          { name: 'Contrato' },
        ),
      ).toBeTruthy();
    });
  });

  it('lê o arquivo aos poucos, com "+" na contagem enquanto há mais', async () => {
    const service = serviceWith(SALES);
    renderServiceWorkspace({ service });
    await boardOnScreen();
    await archive({ service, title: 'Contrato' });
    service.setPageSize(1);
    await archive({ service, title: 'Proposta' });

    await waitFor(() =>
      expect(archiveButton().textContent).toBe('Arquivados (1+)'),
    );
    fireEvent.click(
      within(archiveLane()).getByRole('button', {
        name: 'Carregar mais arquivados',
      }),
    );

    await waitFor(() => {
      expect(archiveButton().textContent).toBe('Arquivados (2)');
      expect(
        within(archiveLane())
          .getAllByRole('button', { name: /arquivado$/ })
          .map((button) => button.getAttribute('aria-label')),
      ).toEqual(['Ver Proposta, arquivado', 'Ver Contrato, arquivado']);
    });
  });

  it('mostra o histórico do card arquivado com um título só', async () => {
    const service = serviceWith(SALES);
    service.seedActivity({
      cardId: 'x',
      entries: [{ type: 'card.description-changed.v1' }],
    });
    renderServiceWorkspace({ service });
    await boardOnScreen();
    await archive({ service, title: 'Contrato' });

    fireEvent.click(
      within(archiveLane()).getByRole('button', {
        name: 'Ver Contrato, arquivado',
      }),
    );

    const dialog = await screen.findByRole('dialog', {
      name: /Card arquivado/,
    });
    expect(await within(dialog).findByText('Descrição alterada.')).toBeTruthy();
    expect(
      within(dialog).getAllByRole('heading', { name: 'Histórico' }),
    ).toHaveLength(1);
  });
});
