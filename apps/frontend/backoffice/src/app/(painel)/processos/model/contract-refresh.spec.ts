/** A reimportação compara pela chave de origem, mantém os ids e marca a operação que saiu do arquivo. */
import { compareContract } from './contract-compare';
import { importContract } from './contract-edits';
import { isMissingFromContract, refreshContract } from './contract-refresh';
import { EMPTY_DECLARATIONS } from './declarations';
import { readDeclarations } from './draft-declarations';
import {
  LIST_OPERATION,
  type ProposedOperation,
  proposalOf,
  RESERVE_OPERATION,
  sequence,
} from './proposal-test-kit';

const declarations = importContract({
  declarations: EMPTY_DECLARATIONS,
  proposal: proposalOf(RESERVE_OPERATION, LIST_OPERATION),
  createId: sequence('a'),
  connectionId: 'con-1',
});
const contractId = declarations.serviceContracts[0].id;
const [reserve, list] = declarations.interfaces[0].operations;

const withField = { ...RESERVE_OPERATION, fields: ['codigo', 'lote'] };
const NEW_OPERATION = {
  sourceKey: 'DELETE /reservas',
  name: 'Cancelar',
  path: '/reservas',
  fields: ['codigo'],
};

function inFile(operation: ProposedOperation) {
  return { ...operation, refusal: null };
}

const source = { format: 'openapi', title: 'Estoque', version: '2' };

function keys(...operations: readonly { sourceKey: string }[]) {
  return operations.map(({ sourceKey }) => sourceKey);
}

describe('compareContract', () => {
  it('separa as iguais, as mudadas, as novas e as que sumiram', () => {
    const comparison = compareContract({
      declarations,
      contractId,
      proposals: [proposalOf(withField)],
      listed: [inFile(withField), inFile(NEW_OPERATION)],
    });

    expect(comparison.changed).toEqual([
      {
        sourceKey: 'POST /reservas',
        name: 'Reservar',
        changes: ['chamada', 'campos da entrada'],
      },
    ]);
    expect(comparison.equal).toEqual([]);
    expect(comparison.added).toEqual([
      { sourceKey: 'DELETE /reservas', name: 'Cancelar' },
    ]);
    expect(comparison.gone).toEqual([
      { sourceKey: 'GET /produtos', name: 'Listar' },
    ]);
  });

  it('diz igual a operação que o arquivo repete', () => {
    const comparison = compareContract({
      declarations,
      contractId,
      proposals: [proposalOf(RESERVE_OPERATION), proposalOf(LIST_OPERATION)],
      listed: [inFile(RESERVE_OPERATION), inFile(LIST_OPERATION)],
    });

    expect(comparison.equal).toHaveLength(2);
    expect(comparison.changed).toEqual([]);
  });
});

describe('compareContract com operação recusada', () => {
  it('separa a que o arquivo novo traz e não dá para importar', () => {
    const comparison = compareContract({
      declarations,
      contractId,
      proposals: [proposalOf(RESERVE_OPERATION)],
      listed: [
        inFile(RESERVE_OPERATION),
        { ...LIST_OPERATION, refusal: 'Corpo binário.' },
      ],
    });

    expect(comparison.gone).toEqual([]);
    expect(comparison.refused).toEqual([
      { sourceKey: 'GET /produtos', name: 'Listar', refusal: 'Corpo binário.' },
    ]);
  });
});

describe('refreshContract sem nada marcado', () => {
  it('grava a origem nova e marca a que sumiu', () => {
    const only = refreshContract({
      declarations,
      contractId,
      source,
      proposal: EMPTY_DECLARATIONS,
      listed: keys(RESERVE_OPERATION),
      marked: new Set(),
      links: new Map(),
      createId: sequence('e'),
    });

    expect(only.serviceContracts[0].source.version).toBe('2');
    expect(isMissingFromContract(only.interfaces[0].operations[1])).toBe(true);
    expect(only.messages).toEqual(declarations.messages);
  });
});

describe('refreshContract sem repetir nome', () => {
  it('mantém o número do segundo contrato do mesmo arquivo', () => {
    const twice = importContract({
      declarations,
      proposal: proposalOf(RESERVE_OPERATION),
      createId: sequence('f'),
    });
    const second = twice.serviceContracts[1].id;

    const again = refreshContract({
      declarations: twice,
      contractId: second,
      source,
      proposal: proposalOf(RESERVE_OPERATION),
      listed: keys(RESERVE_OPERATION),
      marked: new Set(keys(RESERVE_OPERATION)),
      links: new Map(),
      createId: sequence('g'),
    });

    for (const list of [again.messages, again.errors]) {
      const names = list.map(({ name }) => name);
      expect(new Set(names).size).toBe(names.length);
    }
    expect(again.messages.at(-1)?.name).toBe('Reservar: pedido 2');
  });
});

describe('refreshContract', () => {
  const refreshed = refreshContract({
    declarations,
    contractId,
    source,
    proposal: proposalOf(withField, NEW_OPERATION),
    listed: keys(withField, NEW_OPERATION),
    marked: new Set(keys(withField, NEW_OPERATION)),
    links: new Map(),
    createId: sequence('b'),
  });
  const operations = refreshed.interfaces[0].operations;

  it('mantém os ids da operação marcada e passa a valer o conteúdo do arquivo', () => {
    expect(operations[0].id).toBe(reserve.id);
    expect(operations[0].inMessageRef).toBe(reserve.inMessageRef);
    expect(operations[0].errorRefs).toEqual(reserve.errorRefs);
    expect(operations[0].implementationRef).toBe(reserve.implementationRef);
    const message = refreshed.messages.find(
      ({ id }) => id === reserve.inMessageRef,
    );
    const item = refreshed.itemDefinitions.find(
      ({ id }) => id === message?.itemRef,
    );
    expect(Object.keys(item?.structure?.properties ?? {})).toEqual([
      'codigo',
      'lote',
    ]);
    expect(refreshed.messages).toHaveLength(3);
  });

  it('marca a que sumiu e acrescenta a nova no mesmo contrato', () => {
    expect(operations.map(({ id }) => id)).toContain(list.id);
    expect(isMissingFromContract(operations[1])).toBe(true);
    expect(operations[2].name).toBe('Cancelar');
    expect(refreshed.serviceContracts).toHaveLength(1);
    expect(refreshed.serviceContracts[0].bindings).toHaveLength(3);
    expect(refreshed.endPoints).toEqual(declarations.endPoints);
  });

  it('mantém a marca ao abrir o rascunho salvo', () => {
    const tally = { count: 0 };

    const read = readDeclarations(JSON.parse(JSON.stringify(refreshed)), tally);

    const reread = read?.interfaces[0]?.operations[1];
    expect(tally.count).toBe(0);
    expect(reread && isMissingFromContract(reread)).toBe(true);
  });

  it('tira a marca quando a operação volta', () => {
    const back = refreshContract({
      declarations: refreshed,
      contractId,
      source,
      proposal: proposalOf(LIST_OPERATION),
      listed: keys(withField, NEW_OPERATION, LIST_OPERATION),
      marked: new Set(),
      links: new Map(),
      createId: sequence('c'),
    });

    expect(isMissingFromContract(back.interfaces[0].operations[1])).toBe(false);
    expect(back.interfaces[0].operations[1]).not.toHaveProperty(
      'extensionElements',
    );
  });

  it('liga a operação renomeada à antiga e mantém o id', () => {
    const renamed = { ...LIST_OPERATION, sourceKey: 'GET /itens' };

    const linked = refreshContract({
      declarations,
      contractId,
      source,
      proposal: proposalOf(renamed),
      listed: keys(RESERVE_OPERATION, renamed),
      marked: new Set(keys(renamed)),
      links: new Map([['GET /itens', 'GET /produtos']]),
      createId: sequence('d'),
    });

    const [, second] = linked.interfaces[0].operations;
    expect(second.id).toBe(list.id);
    expect(isMissingFromContract(second)).toBe(false);
    expect(
      linked.serviceContracts[0].bindings.map(({ sourceKey }) => sourceKey),
    ).toEqual(['POST /reservas', 'GET /itens']);
  });
});
