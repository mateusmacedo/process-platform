import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { failed, succeeded } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { ProcessProviders } from '@/shared/process/process-providers-test-kit';
import { sampleDocument } from '../document-payload';
import { sampleProcess } from '../model/sample-process';
import { fakeMigrationApi, fakePlan } from './migration-test-kit';
import { MigrationWizard } from './migration-wizard';

const seen = vi.hoisted(() => [] as { plan: { id: string } }[]);

vi.mock('./analysis-step', () => ({
  AnalysisStep: (props: { plan: { id: string } }) => {
    seen.push({ plan: props.plan });
    return null;
  },
}));

const FULL_DOCUMENT = sampleDocument(sampleProcess);
const ONE_NODE_DOCUMENT = sampleDocument({
  ...sampleProcess,
  nodes: sampleProcess.nodes.slice(0, 1),
  edges: [],
});

function processesWithVersions(
  versions: readonly { active?: boolean; document?: typeof FULL_DOCUMENT }[],
) {
  return fakeProcessApi([
    {
      id: 'p-1',
      name: 'Compras',
      document: FULL_DOCUMENT,
      versions: [...versions],
    },
  ]);
}

function renderWizard(
  processes: ReturnType<typeof fakeProcessApi>,
  migration = fakeMigrationApi(),
  workspaceId: string | null = 'w-1',
) {
  render(
    <ProcessProviders processes={processes} workspaceId={workspaceId}>
      <MigrationWizard migrationApi={migration} />
    </ProcessProviders>,
  );
  return migration;
}

async function chooseVersions(from: string, to: string) {
  fireEvent.change(await screen.findByLabelText('Processo'), {
    target: { value: 'p-1' },
  });
  fireEvent.change(await screen.findByLabelText('Versão de origem'), {
    target: { value: from },
  });
  fireEvent.change(await screen.findByLabelText('Versão de destino'), {
    target: { value: to },
  });
}

describe('MigrationWizard', () => {
  beforeEach(() => {
    seen.length = 0;
  });

  it('avisa quando não há espaço de trabalho ativo', () => {
    renderWizard(processesWithVersions([{}, {}]), fakeMigrationApi(), null);
    expect(
      screen.getByText('Escolha um espaço de trabalho para migrar execuções.'),
    ).toBeTruthy();
  });

  it('mostra "Nenhum processo publicado" quando nenhum processo tem versão', async () => {
    renderWizard(fakeProcessApi([{ name: 'Rascunho', versions: [] }]));
    expect(await screen.findByText('Nenhum processo publicado')).toBeTruthy();
  });

  it('mostra a falha da lista de processos e tenta de novo', async () => {
    const processes = processesWithVersions([{}, {}]);
    processes.failNext('listProcesses', failed({ kind: 'network' }));
    renderWizard(processes);
    fireEvent.click(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    );
    expect(await screen.findByLabelText('Processo')).toBeTruthy();
  });

  it('avisa quando o destino não tem versão ativa diferente da origem', async () => {
    renderWizard(processesWithVersions([{}, { active: false }]));
    fireEvent.change(await screen.findByLabelText('Processo'), {
      target: { value: 'p-1' },
    });
    fireEvent.change(await screen.findByLabelText('Versão de origem'), {
      target: { value: '1' },
    });
    expect(
      await screen.findByText('Nenhuma versão ativa para o destino'),
    ).toBeTruthy();
  });

  it('mostra a falha das versões e tenta de novo', async () => {
    const processes = processesWithVersions([{}, {}]);
    processes.failNext('listVersions', failed({ kind: 'timeout' }));
    renderWizard(processes);
    fireEvent.change(await screen.findByLabelText('Processo'), {
      target: { value: 'p-1' },
    });
    fireEvent.click(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    );
    expect(await screen.findByLabelText('Versão de origem')).toBeTruthy();
  });

  it('cria o plano com a origem e o destino escolhidos e mostra o mapa de nós', async () => {
    const migration = renderWizard(processesWithVersions([{}, {}]));
    await chooseVersions('1', '2');
    fireEvent.click(screen.getByRole('button', { name: 'Continuar' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Continuar' }));

    await waitFor(() =>
      expect(migration.createPlan).toHaveBeenCalledWith(
        expect.objectContaining({
          workspaceId: 'w-1',
          processId: 'p-1',
          fromVersion: 1,
          toVersion: 2,
        }),
      ),
    );
    expect(
      await screen.findByRole('table', {
        name: /Nós da origem e o nó de destino/,
      }),
    ).toBeTruthy();
  });

  it('destaca o nó da origem que não tem o mesmo ID no destino', async () => {
    renderWizard(processesWithVersions([{}, { document: ONE_NODE_DOCUMENT }]));
    await chooseVersions('1', '2');
    fireEvent.click(screen.getByRole('button', { name: 'Continuar' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Continuar' }));

    expect(
      await screen.findAllByText('Sem nó de mesmo ID no destino'),
    ).not.toHaveLength(0);
  });

  it('grava o mapa com a revisão do plano lida', async () => {
    const migration = renderWizard(processesWithVersions([{}, {}]));
    await chooseVersions('1', '2');
    fireEvent.click(screen.getByRole('button', { name: 'Continuar' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Continuar' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Gravar mapa' }));

    expect(await screen.findByText('Mapa gravado.')).toBeTruthy();
    expect(migration.replaceNodeMap).toHaveBeenCalledWith(
      expect.objectContaining({ planId: 'plan-1', revision: 1 }),
    );
  });

  it('com a revisão recusada (412), recarrega o plano e mantém a edição na tela', async () => {
    const migration = renderWizard(
      processesWithVersions([{}, { document: FULL_DOCUMENT }]),
      fakeMigrationApi({
        replaceNodeMap: vi.fn(async () =>
          failed({ kind: 'conflict', status: 412 }),
        ),
        viewPlan: vi.fn(async () => succeeded(fakePlan({ revision: 3 }))),
      }),
    );
    await chooseVersions('1', '2');
    fireEvent.click(screen.getByRole('button', { name: 'Continuar' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Continuar' }));
    const select = await screen.findByLabelText(/Nó de destino para Início/);
    fireEvent.change(select, { target: { value: '' } });
    fireEvent.click(screen.getByRole('button', { name: 'Gravar mapa' }));

    expect(
      await screen.findByText(/O plano mudou em outro lugar/),
    ).toBeTruthy();
    expect(migration.viewPlan).toHaveBeenCalledWith(
      expect.objectContaining({ planId: 'plan-1' }),
    );
    expect(
      (screen.getByLabelText(/Nó de destino para Início/) as HTMLSelectElement)
        .value,
    ).toBe('');
  });

  it('com a gravação recusada (422), mostra o motivo sem perder a edição', async () => {
    renderWizard(
      processesWithVersions([{}, { document: FULL_DOCUMENT }]),
      fakeMigrationApi({
        replaceNodeMap: vi.fn(async () =>
          failed({
            kind: 'invalid',
            status: 422,
            problem: {
              type: 'about:blank',
              title: 'Mapa inválido',
              status: 422,
              detail: 'O nó de destino não existe mais.',
            },
          }),
        ),
      }),
    );
    await chooseVersions('1', '2');
    fireEvent.click(screen.getByRole('button', { name: 'Continuar' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Continuar' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Gravar mapa' }));

    expect(
      await screen.findByText('O nó de destino não existe mais.'),
    ).toBeTruthy();
  });

  it('mostra a falha ao criar o plano e tenta de novo', async () => {
    const createPlan = vi
      .fn()
      .mockResolvedValueOnce(failed({ kind: 'server' }))
      .mockResolvedValue(succeeded(fakePlan()));
    renderWizard(
      processesWithVersions([{}, {}]),
      fakeMigrationApi({ createPlan }),
    );
    await chooseVersions('1', '2');
    fireEvent.click(screen.getByRole('button', { name: 'Continuar' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Continuar' }));
    fireEvent.click(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    );

    expect(
      await screen.findByRole('table', {
        name: /Nós da origem e o nó de destino/,
      }),
    ).toBeTruthy();
    expect(createPlan).toHaveBeenCalledTimes(2);
  });

  it('mostra a análise com o plano pronto', async () => {
    renderWizard(processesWithVersions([{}, {}]));
    await chooseVersions('1', '2');
    fireEvent.click(screen.getByRole('button', { name: 'Continuar' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Continuar' }));

    await waitFor(() =>
      expect(seen.some((item) => item.plan.id === 'plan-1')).toBe(true),
    );
  });
});
