import { render, renderHook, screen } from '@testing-library/react';

import { apiResponse } from '@/shared/api/api-test-kit';

import { useElementIssues } from './issues-context';
import ProcessesPage, { metadata } from './page';
import { mockReactFlow } from './react-flow-test-setup';
import { TEST_STARTER } from './workspace-test-kit';

mockReactFlow();

// WHY: o desenho do processo inicial de verdade tem dezenas de blocos e passa do limite do teste quando a suíte
// inteira disputa a máquina; o que esta página deve é entregar o processo inicial ao catálogo, seja ele qual for.
vi.mock('./starter-process', async () => {
  const kit = await import('./workspace-test-kit');
  return { starterProcess: () => kit.TEST_STARTER };
});

describe('ProcessesPage', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.unstubAllGlobals();
    vi.resetModules();
  });

  it('mostra o título e abre o editor com o processo inicial', async () => {
    render(<ProcessesPage />);

    expect(
      screen.getByRole('heading', { level: 1, name: 'Editor de processos' }),
    ).toBeTruthy();
    expect(screen.getByText('Beta')).toBeTruthy();
    expect(
      screen.getByText(
        'Em teste: pode mudar. O rascunho fica salvo neste navegador.',
      ),
    ).toBeTruthy();
    const process = (await screen.findByLabelText(
      'Processo',
    )) as HTMLSelectElement;
    expect(process.selectedOptions[0].textContent).toBe(TEST_STARTER.name);
    expect(await screen.findByText('Primeira etapa')).toBeTruthy();
  });

  it('diz que o rascunho fica no servidor quando a API do painel está ligada', async () => {
    vi.resetModules();
    vi.stubEnv('NEXT_PUBLIC_API_URL', 'http://127.0.0.1:4010');
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => apiResponse({ body: [] })),
    );
    const { default: RemotePage } = await import('./page');

    render(<RemotePage />);

    expect(
      screen.getByText(
        'Em teste: pode mudar. O rascunho fica salvo no servidor.',
      ),
    ).toBeTruthy();
    expect(await screen.findByText(/Crie um processo novo/)).toBeTruthy();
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
