import {
  act,
  fireEvent,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import { succeeded } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { sampleProcess } from './model/sample-process';
import { mockReactFlow } from './react-flow-test-setup';
import {
  button,
  canvas,
  documentOf,
  renderWorkspace,
  settleValidation,
  twoProcesses,
} from './workspace-test-kit';

mockReactFlow();

afterEach(() => {
  window.history.replaceState(null, '', '/');
});

const HISTORY = 'Histórico do rascunho';

function revision(number: number) {
  return {
    id: `rev-${number}`,
    number,
    author: 'pessoa-9',
    at: '2026-12-30T12:00:00Z',
    hash: `h-${number}`,
  };
}

async function twoRevisions() {
  return succeeded({ items: [revision(2), revision(1)], nextCursor: null });
}

async function click(name: string) {
  await act(async () => {
    fireEvent.click(await screen.findByRole('button', { name }));
  });
}

describe('ProcessWorkspace: histórico e conjuntos de exemplo', () => {
  it('volta pelo botão da barra, recarrega o editor e devolve o foco', async () => {
    const fake = fakeProcessApi(twoProcesses());
    const api = {
      ...fake,
      listRevisionPage: twoRevisions,
      restoreRevision: async () => {
        fake.writeElsewhere('p-1', documentOf(sampleProcess));
        return fake.readDraft({ workspaceId: 'w-1', processId: 'p-1' });
      },
    };
    await renderWorkspace({ api });
    fireEvent.click(button('Inserir Temporizador'));

    button(HISTORY).focus();
    await click(HISTORY);
    await click('Voltar à revisão 1');
    await click('Voltar à revisão');

    expect(
      await screen.findByText('Rascunho voltou à revisão 1.'),
    ).toBeDefined();
    await waitFor(() =>
      expect(within(canvas()).queryByText('Temporizador')).toBeNull(),
    );
    await click('Fechar');
    await waitFor(() => expect(document.activeElement).toBe(button(HISTORY)));
  });

  it('sem processes:update, mostra o histórico sem o botão de voltar', async () => {
    const api = {
      ...fakeProcessApi(twoProcesses()),
      listRevisionPage: twoRevisions,
    };
    await renderWorkspace({ api, permissions: ['processes:read'] });

    await click(HISTORY);

    expect(
      await screen.findByRole('button', {
        name: 'Comparar com a atual: revisão 1',
      }),
    ).toBeDefined();
    expect(
      screen.queryByRole('button', { name: /^Voltar à revisão/ }),
    ).toBeNull();
  });

  it('carregar um conjunto manda ao simulador o início, a entrada e as respostas', async () => {
    const api = fakeProcessApi(twoProcesses());
    const content = {
      start: { type: 'manual' } as never,
      input: { valor: 10 } as never,
      answers: [{ type: 'complete', step: 'nenhuma' }] as never,
    };
    await api.createSampleSet({
      workspaceId: 'w-1',
      processId: 'p-1',
      name: 'Feliz',
      ...content,
      idempotencyKey: 'k',
    });
    const simulate = vi.spyOn(api, 'simulateProcess');
    await renderWorkspace({ api });
    await settleValidation();

    await click('Simular');
    const selector = await screen.findByRole('combobox', {
      name: 'Conjunto de exemplo',
    });
    const option = within(selector).getByRole<HTMLOptionElement>('option', {
      name: 'Feliz',
    });
    fireEvent.change(selector, { target: { value: option.value } });
    await click('Carregar');

    await waitFor(() =>
      expect(simulate).toHaveBeenLastCalledWith(
        expect.objectContaining(content),
      ),
    );
  });
});
