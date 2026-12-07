import { fireEvent, screen, within } from '@testing-library/react';

import {
  openServiceCard,
  renderServiceWorkspace,
  serviceWith,
  settle,
} from './service-screen-test-kit';
import type { BoardSeed } from './store/board-service-test-kit';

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

async function archive(title: string): Promise<void> {
  const dialog = await openServiceCard(title);
  fireEvent.click(
    within(dialog).getByRole('button', { name: 'Arquivar card' }),
  );
  await settle();
}

describe('arquivo do quadro com a API ligada', () => {
  afterEach(() => localStorage.clear());

  it('lê o arquivo do serviço e o relê depois de arquivar', async () => {
    renderServiceWorkspace(serviceWith(SALES));
    await settle();
    expect(archiveButton().textContent).toBe('Arquivados (0)');

    await archive('Contrato');

    expect(
      within(archiveLane()).getByRole('button', {
        name: 'Ver Contrato, arquivado',
      }),
    ).toBeTruthy();
    expect(archiveButton().textContent).toBe('Arquivados (1)');
  });

  it('restaura pelo arquivo e tira o card dele', async () => {
    renderServiceWorkspace(serviceWith(SALES));
    await settle();
    await archive('Contrato');

    fireEvent.click(archiveButton());
    const dialog = screen.getByRole('dialog', { name: 'Cards arquivados' });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Restaurar Contrato' }),
    );
    await settle();

    expect(within(dialog).getByText('Nenhum card arquivado.')).toBeTruthy();
    expect(
      within(screen.getByRole('region', { name: 'A fazer' })).getByRole(
        'button',
        { name: 'Contrato' },
      ),
    ).toBeTruthy();
  });

  it('lê o arquivo aos poucos, com "+" na contagem enquanto há mais', async () => {
    const service = serviceWith(SALES);
    renderServiceWorkspace(service);
    await settle();
    await archive('Contrato');
    service.pageSize = 1;
    await archive('Proposta');

    expect(archiveButton().textContent).toBe('Arquivados (1+)');
    fireEvent.click(
      within(archiveLane()).getByRole('button', {
        name: 'Carregar mais arquivados',
      }),
    );
    await settle();

    expect(archiveButton().textContent).toBe('Arquivados (2)');
    expect(
      within(archiveLane())
        .getAllByRole('button', { name: /arquivado$/ })
        .map((button) => button.getAttribute('aria-label')),
    ).toEqual(['Ver Proposta, arquivado', 'Ver Contrato, arquivado']);
  });

  it('mostra o histórico do card arquivado com um título só', async () => {
    const service = serviceWith(SALES);
    service.seedActivity('x', [{ type: 'card.description-changed.v1' }]);
    renderServiceWorkspace(service);
    await settle();
    await archive('Contrato');

    fireEvent.click(
      within(archiveLane()).getByRole('button', {
        name: 'Ver Contrato, arquivado',
      }),
    );
    await settle();

    const dialog = screen.getByRole('dialog', { name: /Card arquivado/ });
    expect(within(dialog).getByText('Descrição alterada.')).toBeTruthy();
    expect(
      within(dialog).getAllByRole('heading', { name: 'Histórico' }),
    ).toHaveLength(1);
  });
});
