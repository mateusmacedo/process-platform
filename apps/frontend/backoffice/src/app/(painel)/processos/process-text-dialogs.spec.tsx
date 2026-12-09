import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import type { VersionSummary } from '@/shared/api/process-contract';

import {
  ArchivedProcessesDialog,
  ProcessVersionsDialog,
  publishedAtText,
} from './process-list-dialogs';
import {
  ProcessDescriptionDialog,
  ProcessNameDialog,
} from './process-text-dialogs';

interface RenderNameParams {
  readonly onSave?: (name: string) => Promise<string | null>;
  readonly initialName?: string;
}

function renderName(params: RenderNameParams = {}) {
  const onSave = vi.fn(params.onSave ?? (async () => null));
  render(
    <ProcessNameDialog
      title="Novo processo"
      confirmLabel="Criar processo"
      initialName={params.initialName ?? ''}
      onSave={onSave}
      onCancel={vi.fn()}
    />,
  );
  return onSave;
}

async function nameForm() {
  return screen.findByRole('dialog', { name: 'Novo processo' });
}

function submit(form: HTMLElement) {
  fireEvent.submit(
    within(form)
      .getByLabelText('Nome do processo')
      .closest('form') as HTMLFormElement,
  );
}

describe('ProcessNameDialog', () => {
  it('pede o nome ao enviar vazio, sem chamar o serviço', async () => {
    const onSave = renderName();
    const form = await nameForm();
    const name = within(form).getByLabelText('Nome do processo');

    expect(within(form).queryByText('Informe o nome do processo.')).toBeNull();
    submit(form);

    const feedback = within(form).getByText('Informe o nome do processo.');
    expect(name.getAttribute('aria-describedby')).toBe(feedback.id);
    expect(onSave).not.toHaveBeenCalled();
  });

  it('envia o nome sem os espaços das pontas, também com Enter', async () => {
    const onSave = renderName({ initialName: ' Atendimento ' });
    const form = await nameForm();

    submit(form);

    await waitFor(() => expect(onSave).toHaveBeenCalledWith('Atendimento'));
  });

  it('mostra sob o campo a recusa do serviço e a tira quando o nome muda', async () => {
    renderName({
      initialName: 'Compras',
      onSave: async () => 'Já existe um processo com esse nome neste espaço.',
    });
    const form = await nameForm();

    submit(form);

    const feedback = await within(form).findByText(
      'Já existe um processo com esse nome neste espaço.',
    );
    const name = within(form).getByLabelText('Nome do processo');
    expect(name.getAttribute('aria-describedby')).toBe(feedback.id);
    expect(name.getAttribute('aria-invalid')).toBe('true');
    fireEvent.change(name, { target: { value: 'Compras 2' } });
    expect(
      within(form).queryByText(
        'Já existe um processo com esse nome neste espaço.',
      ),
    ).toBeNull();
    expect(name.getAttribute('aria-invalid')).toBeNull();
    expect(name.getAttribute('aria-describedby')).toBeNull();
  });

  it('não envia de novo enquanto o serviço ainda não respondeu', async () => {
    let release = () => {};
    const gate = new Promise<null>((resolve) => {
      release = () => resolve(null);
    });
    const onSave = renderName({ initialName: 'Compras', onSave: () => gate });
    const form = await nameForm();

    submit(form);
    submit(form);

    expect(onSave).toHaveBeenCalledTimes(1);
    release();
    await waitFor(() => expect(onSave).toHaveBeenCalledTimes(1));
  });
});

describe('ProcessDescriptionDialog', () => {
  it('envia a descrição sem os espaços das pontas', async () => {
    const onSave = vi.fn();
    render(
      <ProcessDescriptionDialog
        initialDescription=""
        onSave={onSave}
        onCancel={vi.fn()}
      />,
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Editar descrição',
    });

    fireEvent.change(within(dialog).getByLabelText('Descrição do processo'), {
      target: { value: '  Compras da área  ' },
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Salvar descrição' }),
    );

    expect(onSave).toHaveBeenCalledWith('Compras da área');
  });
});

describe('publishedAtText', () => {
  it('mostra data e hora no formato do Brasil', () => {
    expect(publishedAtText('2026-11-20T10:00:00.000Z')).toMatch(
      /^20\/11\/2026,? \d{2}:\d{2}$/,
    );
  });
});

describe('ArchivedProcessesDialog', () => {
  const archived = [
    {
      id: 'p-9',
      name: 'Antigo',
      description: null,
      archived: true,
      draftRevision: { id: 'r-1', number: 1 },
      lastVersion: null,
      updatedAt: '2026-12-01T10:00:00.000Z',
      revision: 1,
    },
  ];

  it('diz quando não há processo arquivado', async () => {
    render(
      <ArchivedProcessesDialog
        archived={[]}
        canRestore
        onRestore={vi.fn()}
        onClose={vi.fn()}
      />,
    );

    expect(await screen.findByText('Nenhum processo arquivado.')).toBeTruthy();
  });

  it('restaura o processo escolhido', async () => {
    const onRestore = vi.fn();
    render(
      <ArchivedProcessesDialog
        archived={archived}
        canRestore
        onRestore={onRestore}
        onClose={vi.fn()}
      />,
    );

    fireEvent.click(
      await screen.findByRole('button', { name: 'Restaurar Antigo' }),
    );

    expect(onRestore).toHaveBeenCalledWith('p-9');
  });

  it('lista o arquivado sem o Restaurar a quem não pode restaurar', async () => {
    render(
      <ArchivedProcessesDialog
        archived={archived}
        canRestore={false}
        onRestore={vi.fn()}
        onClose={vi.fn()}
      />,
    );

    expect(await screen.findByText('Antigo')).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Restaurar Antigo' }),
    ).toBeNull();
  });
});

describe('ProcessVersionsDialog', () => {
  const versions: readonly VersionSummary[] = [
    {
      number: 1,
      hash: 'a',
      sourceRevision: 'r-1',
      author: 'Ana',
      at: '2026-12-01T10:00:00.000Z',
      active: true,
    },
    {
      number: 2,
      hash: 'b',
      sourceRevision: 'r-2',
      author: 'Ana',
      at: '2026-12-02T10:00:00.000Z',
      active: false,
    },
  ];

  function renderVersions(
    reading: Parameters<typeof ProcessVersionsDialog>[0]['reading'],
    canDeactivate = true,
    canOpenAsDraft = true,
  ) {
    const handlers = {
      onOpenVersion: vi.fn(),
      onDeactivate: vi.fn(async () => null as string | null),
      onRetry: vi.fn(),
      onClose: vi.fn(),
    };
    render(
      <ProcessVersionsDialog
        processName="Compras"
        reading={reading}
        canOpenAsDraft={canOpenAsDraft}
        canDeactivate={canDeactivate}
        compare={<p>Comparação</p>}
        {...handlers}
      />,
    );
    return handlers;
  }

  it('mostra a espera enquanto as versões são lidas', async () => {
    renderVersions({ kind: 'loading' });

    expect(await screen.findByText('Carregando as versões…')).toBeTruthy();
  });

  it('mostra o motivo da falha e lê de novo quando a pessoa pede', async () => {
    const { onRetry } = renderVersions({
      kind: 'failed',
      message: 'O serviço de processos não respondeu a tempo.',
    });

    expect(
      await screen.findByText('O serviço de processos não respondeu a tempo.'),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    expect(onRetry).toHaveBeenCalledTimes(1);
  });

  it('lista da mais nova para a mais antiga, marca a desativada e abre a versão como rascunho', async () => {
    const { onOpenVersion } = renderVersions({ kind: 'ready', versions });

    const dialog = await screen.findByRole('dialog', {
      name: 'Versões de Compras',
    });
    const names = within(dialog)
      .getAllByText(/^Versão \d$/)
      .map((item) => item.textContent);
    expect(names).toEqual(['Versão 2', 'Versão 1']);
    expect(within(dialog).getByText('Desativada')).toBeTruthy();
    fireEvent.click(
      within(dialog).getByRole('button', {
        name: 'Abrir a versão 1 como rascunho',
      }),
    );

    expect(onOpenVersion).toHaveBeenCalledWith(versions[0]);
  });

  it('oferece o Desativar só na versão ativa, e só a quem pode', async () => {
    renderVersions({ kind: 'ready', versions });
    const dialog = await screen.findByRole('dialog', {
      name: 'Versões de Compras',
    });

    expect(
      within(dialog).getByRole('button', { name: 'Desativar a versão 1' }),
    ).toBeTruthy();
    expect(
      within(dialog).queryByRole('button', { name: 'Desativar a versão 2' }),
    ).toBeNull();
  });

  it('não oferece o "Abrir como rascunho" sem a permissão de atualizar', async () => {
    renderVersions({ kind: 'ready', versions }, true, false);
    const dialog = await screen.findByRole('dialog', {
      name: 'Versões de Compras',
    });

    expect(
      within(dialog).queryByRole('button', { name: /como rascunho$/ }),
    ).toBeNull();
    expect(within(dialog).getByText('Versão 1')).toBeTruthy();
  });

  it('não oferece o Desativar sem a permissão de publicar', async () => {
    renderVersions({ kind: 'ready', versions }, false);
    const dialog = await screen.findByRole('dialog', {
      name: 'Versões de Compras',
    });

    expect(
      within(dialog).queryByRole('button', { name: /^Desativar/ }),
    ).toBeNull();
  });

  it('desativa a versão só depois da confirmação e mostra a recusa do serviço', async () => {
    const { onDeactivate } = renderVersions({ kind: 'ready', versions });
    onDeactivate.mockResolvedValueOnce('Não foi possível desativar a versão.');
    const dialog = await screen.findByRole('dialog', {
      name: 'Versões de Compras',
    });

    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Desativar a versão 1' }),
    );
    expect(onDeactivate).not.toHaveBeenCalled();
    fireEvent.click(
      within(dialog).getByRole('button', {
        name: 'Confirmar a desativação da versão 1',
      }),
    );

    expect(onDeactivate).toHaveBeenCalledWith(1);
    expect(await within(dialog).findByRole('alert')).toBeTruthy();
    expect(within(dialog).getByRole('alert').textContent).toBe(
      'Não foi possível desativar a versão.',
    );
  });

  it('mostra a comparação junto da lista', async () => {
    renderVersions({ kind: 'ready', versions });

    expect(await screen.findByText('Comparação')).toBeTruthy();
  });
});
