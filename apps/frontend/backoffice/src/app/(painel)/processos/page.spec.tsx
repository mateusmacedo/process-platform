import { render, renderHook, screen } from '@testing-library/react';

import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { ProcessProviders } from '@/shared/process/process-providers-test-kit';

import { useElementIssues } from './issues-context';
import ProcessesPage, { metadata } from './page';
import { mockReactFlow } from './react-flow-test-setup';
import { twoProcesses } from './workspace-test-kit';

mockReactFlow();

afterEach(() => {
  window.history.replaceState(null, '', '/');
});

describe('ProcessesPage', () => {
  it('mostra o título e abre o editor com o primeiro processo do espaço', async () => {
    render(
      <ProcessProviders processes={fakeProcessApi(twoProcesses())}>
        <ProcessesPage />
      </ProcessProviders>,
    );

    expect(
      screen.getByRole('heading', { level: 1, name: 'Editor de processos' }),
    ).toBeTruthy();
    expect(screen.getByText('Beta')).toBeTruthy();
    expect(
      screen.getByText(
        'Em teste: pode mudar. O rascunho fica salvo no servidor.',
      ),
    ).toBeTruthy();
    const process = (await screen.findByLabelText(
      'Processo',
    )) as HTMLSelectElement;
    expect(process.selectedOptions[0].textContent).toBe('Meu processo');
    expect(await screen.findByText('Etapa de compras')).toBeTruthy();
  });

  it('define o título da aba', () => {
    expect(metadata.title).toBe('Processos');
  });
});

describe('useElementIssues', () => {
  it('exige o IssuesProvider', () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);

    expect(() => renderHook(() => useElementIssues('x'))).toThrow(
      'useElementIssues precisa estar dentro do IssuesProvider.',
    );
  });
});
