/** O contrato já importado na aba: conexão, remoção e reimportação. */
import {
  cleanup,
  fireEvent,
  render,
  screen,
  within,
} from '@testing-library/react';

import { EMPTY_DECLARATIONS } from '../../model/declarations';
import {
  LIST_OPERATION,
  RESERVE_OPERATION,
} from '../../model/proposal-test-kit';
import { block } from '../../model/test-graph';
import { DefinitionsDialog } from '../definitions-dialog';
import type { DefinitionsHarnessParams } from '../definitions-test-kit';
import type { DefinitionsEditor } from '../definitions-types';
import {
  button,
  chooseFile,
  fakeReader,
  importOperations,
  openImport,
  preview,
} from './contract-import-test-kit';

const NO_EDITOR: DefinitionsEditor = {
  changeDeclarations: () => {},
  createId: () => 'novo',
  pinDataKeys: () => {},
  canUndo: false,
  canRedo: false,
  undo: () => {},
  redo: () => {},
};

describe('o contrato na aba', () => {
  async function imported(params: Partial<DefinitionsHarnessParams> = {}) {
    const seen = openImport(params);
    await importOperations('Reservar', 'Listar');
    fireEvent.change(
      screen.getByRole('combobox', { name: 'Conexão do serviço' }),
      { target: { value: 'con-1' } },
    );
    await preview();
    fireEvent.click(button('Usar no processo'));
    return seen;
  }

  function card() {
    return within(screen.getByRole('region', { name: 'Contrato Estoque' }));
  }

  const calling = {
    nodes: [
      block({
        id: 'n',
        type: 'automated-task',
        data: {
          label: 'Chamar',
          operationRef: 'novo-8',
          connectionId: 'con-1',
        },
      }),
    ],
    edges: [],
  };

  it('troca a conexão do serviço e a dos blocos que usavam a antiga', async () => {
    const seen = await imported({ graph: calling });

    fireEvent.change(card().getByRole('combobox'), {
      target: { value: 'con-2' },
    });

    expect(seen.current.endPoints[0]?.connectionId).toBe('con-2');
    expect(seen.graph?.nodes[0]?.data.connectionId).toBe('con-2');
  });

  it('remove o contrato e o que só ele usava', async () => {
    const seen = await imported();

    fireEvent.click(button('Remover o contrato Estoque'));

    expect(seen.current).toEqual(EMPTY_DECLARATIONS);
  });

  it('recusa remover o contrato em uso e diz onde', async () => {
    const seen = await imported({ graph: calling });

    fireEvent.click(button('Remover o contrato Estoque'));

    expect(screen.getByRole('alert').textContent).toContain('bloco "Chamar"');
    expect(seen.current.serviceContracts).toHaveLength(1);
  });

  it('reimporta mantendo os ids e marcando a que sumiu', async () => {
    const contractReader = fakeReader();
    const seen = await imported({ contractReader });
    const before = seen.current.interfaces[0]?.operations ?? [];
    contractReader.mockImplementation(
      fakeReader({
        operations: [{ ...RESERVE_OPERATION, fields: ['codigo', 'lote'] }],
      }),
    );

    fireEvent.click(button('Atualizar com novo arquivo: Estoque'));
    expect(
      screen.getByRole('dialog', { name: 'Atualizar contrato' }),
    ).toBeDefined();
    chooseFile('Arquivo do contrato');
    const changed = await screen.findByRole<HTMLInputElement>('checkbox', {
      name: 'Reservar',
    });
    expect(changed.checked).toBe(true);
    expect(screen.getByText('Listar: fica no processo, marcada')).toBeDefined();
    await preview();
    fireEvent.click(button('Usar no processo'));

    const after = seen.current.interfaces[0]?.operations ?? [];
    expect(after.map(({ id }) => id)).toEqual(before.map(({ id }) => id));
    expect(screen.getByText('Não está mais no contrato')).toBeDefined();
  });

  it('liga a operação renomeada à antiga', async () => {
    const contractReader = fakeReader();
    const seen = await imported({ contractReader });
    const list = seen.current.interfaces[0]?.operations[1];
    contractReader.mockImplementation(
      fakeReader({
        operations: [
          RESERVE_OPERATION,
          { ...LIST_OPERATION, sourceKey: 'GET /itens', name: 'Listar itens' },
        ],
      }),
    );
    fireEvent.click(button('Atualizar com novo arquivo: Estoque'));
    chooseFile('Arquivo do contrato');

    const link = await screen.findByRole('combobox', {
      name: 'Operação que Listar itens substitui',
    });
    fireEvent.change(link, { target: { value: 'GET /produtos' } });
    await preview();
    fireEvent.click(button('Usar no processo'));

    const renamed = seen.current.interfaces[0]?.operations[1];
    expect(renamed?.id).toBe(list?.id);
    expect(renamed?.name).toBe('Listar itens');
  });
});

describe('o cartão e os problemas do contrato', () => {
  it('mostra o problema do ponto de acesso e o do contrato, e abre em Serviços', async () => {
    const seen = openImport();
    await importOperations('Reservar');
    await preview();
    fireEvent.click(button('Usar no processo'));
    const [endPoint] = seen.current.endPoints;
    const [contract] = seen.current.serviceContracts;
    const issue = (itemId: string, message: string) => ({
      key: message,
      message,
      severity: 'warning' as const,
      itemId,
    });
    cleanup();

    render(
      <DefinitionsDialog
        declarations={seen.current}
        graph={{ nodes: [], edges: [] }}
        issues={[
          issue(endPoint?.id ?? '', 'O ponto de acesso está sem conexão.'),
          issue(contract?.id ?? '', 'O contrato precisa de um ponto.'),
        ]}
        readOnly={false}
        onClose={() => {}}
        editor={NO_EDITOR}
      />,
    );

    const card = within(
      screen.getByRole('region', { name: 'Contrato Estoque' }),
    );
    expect(card.getByText('O ponto de acesso está sem conexão.')).toBeDefined();
    expect(card.getByText('O contrato precisa de um ponto.')).toBeDefined();
  });
});

describe('o cartão e as interfaces do contrato', () => {
  async function importNext(name: string) {
    await importOperations(name);
    await preview();
    fireEvent.click(button('Usar no processo'));
  }

  it('diz quantas operações o contrato tem', async () => {
    openImport();
    await importOperations('Reservar', 'Listar');
    await preview();
    fireEvent.click(button('Usar no processo'));

    expect(
      screen.getByRole('region', { name: 'Contrato Estoque' }).textContent,
    ).toContain('2 operações');
  });

  it('põe cada contrato acima das interfaces dele', async () => {
    openImport();
    await importNext('Reservar');
    await importNext('Listar');

    const names = screen
      .getAllByRole('region', { name: /^(Contrato|Interface) / })
      .map(
        (region) =>
          document.getElementById(region.getAttribute('aria-labelledby') ?? '')
            ?.textContent,
      );

    expect(names).toEqual([
      'Contrato Estoque',
      'Interface Estoque',
      'Contrato Estoque 2',
      'Interface Estoque 2',
    ]);
    expect(
      screen.getByRole('region', { name: 'Contrato Estoque 2' }).textContent,
    ).toContain('1 operação');
  });
});
