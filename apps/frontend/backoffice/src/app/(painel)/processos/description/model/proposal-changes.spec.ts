import type { BlockData, GraphEdge, GraphNode } from '../../model/blocks';
import type { ProcessDocument } from '../../model/document';
import { proposalChanges } from './proposal-changes';

interface NodeValues {
  readonly type?: string;
  readonly data?: Partial<BlockData>;
}

function node(id: string, values: NodeValues = {}): GraphNode {
  return {
    id,
    type: values.type ?? 'task',
    position: { x: 0, y: 0 },
    data: { label: `Bloco ${id}`, ...values.data },
  };
}

function edge(source: string, target: string, port?: string): GraphEdge {
  return {
    id: `${source}-${port ?? ''}-${target}`,
    source,
    target,
    ...(port === undefined ? {} : { sourceHandle: port }),
  };
}

function documentOf(
  nodes: readonly GraphNode[],
  edges: readonly GraphEdge[] = [],
): ProcessDocument {
  return { version: 2, lanes: [], graph: { nodes, edges } };
}

interface Comparison {
  readonly document: ProcessDocument;
  readonly proposed: ProcessDocument;
  readonly levelPath?: readonly string[];
}

function changesOf({ document, proposed, levelPath = [] }: Comparison) {
  return proposalChanges({
    document,
    proposed,
    levelPath,
    responsibleText: (data) => data.role ?? 'Qualquer membro',
    activityText: (id) => `Atividade ${id}`,
  }).map(({ block, subject, before, after }) => ({
    block,
    subject,
    before,
    after,
  }));
}

function gateway(condition: string | undefined, ...extra: string[]) {
  const branches = [
    { id: 'sim', label: 'Sim', condition },
    ...extra.map((id) => ({ id, label: id })),
  ];
  return node('g', { data: { branches } });
}

describe('proposalChanges: ligações', () => {
  const nodes = [node('a'), node('b'), node('c')];

  it('mostra o destino de antes e o de depois do bloco que já existia', () => {
    const changes = changesOf({
      document: documentOf(nodes, [edge('a', 'b')]),
      proposed: documentOf(nodes, [edge('a', 'c')]),
    });

    expect(changes).toEqual([
      {
        block: 'Bloco a',
        subject: 'Ligação',
        before: 'Bloco b',
        after: 'Bloco c',
      },
    ]);
  });

  it('diz "Nenhum" no lado em que a porta não tem ligação', () => {
    const added = changesOf({
      document: documentOf(nodes),
      proposed: documentOf(nodes, [edge('a', 'b')]),
    });
    const removed = changesOf({
      document: documentOf(nodes, [edge('a', 'b')]),
      proposed: documentOf(nodes),
    });

    expect(added[0]).toMatchObject({ before: 'Nenhum', after: 'Bloco b' });
    expect(removed[0]).toMatchObject({ before: 'Bloco b', after: 'Nenhum' });
  });

  it('junta os destinos da mesma porta e usa o id do destino que não existe', () => {
    const changes = changesOf({
      document: documentOf(nodes, [edge('a', 'b')]),
      proposed: documentOf(nodes, [edge('a', 'b'), edge('a', 'sumido')]),
    });

    expect(changes[0]).toMatchObject({ after: 'Bloco b, sumido' });
  });

  it('nomeia a ligação pelo ramo de onde ela sai', () => {
    const withBranch = [gateway('x > 1'), node('b'), node('c')];

    const changes = changesOf({
      document: documentOf(withBranch, [edge('g', 'b', 'sim')]),
      proposed: documentOf(withBranch, [edge('g', 'c', 'sim')]),
    });

    expect(changes[0]).toMatchObject({ subject: 'Ligação do ramo Sim' });
  });
});

describe('proposalChanges: ramos e campos', () => {
  it('diz "Sem condição" no lado em que a condição está vazia', () => {
    const added = changesOf({
      document: documentOf([gateway('')]),
      proposed: documentOf([gateway('x > 1')]),
    });
    const removed = changesOf({
      document: documentOf([gateway('x > 1')]),
      proposed: documentOf([gateway(undefined)]),
    });

    expect(added[0]).toMatchObject({
      subject: 'Condição do ramo Sim',
      before: 'Sem condição',
      after: 'x > 1',
    });
    expect(removed[0]).toMatchObject({ after: 'Sem condição' });
  });

  it('não compara a condição do ramo que é novo', () => {
    const changes = changesOf({
      document: documentOf([gateway('x > 1')]),
      proposed: documentOf([gateway('x > 1', 'outro')]),
    });

    expect(changes.map((change) => change.subject)).toEqual(['Ramos']);
  });

  it('mostra a regra de exibição do campo que já existia, e só a lista do novo', () => {
    const field = (id: string, visibleWhen?: string) => ({
      id,
      key: id,
      label: id,
      type: 'text' as const,
      required: false,
      visibleWhen,
    });
    const form = (...fields: ReturnType<typeof field>[]) =>
      documentOf([node('f', { data: { fields } })]);

    const changes = changesOf({
      document: form(field('valor')),
      proposed: form(field('valor', 'x > 1'), field('motivo', 'x > 2')),
    });

    expect(changes.map((change) => change.subject)).toEqual([
      'Campos do formulário',
      'Regra de exibição do campo valor',
    ]);
    expect(changes[1]).toMatchObject({ before: 'Sempre visível' });
  });
});

describe('proposalChanges: níveis e nada mudado', () => {
  function inside(role: string): ProcessDocument {
    const process = {
      nodes: [node('i', { data: { role } })],
      edges: [],
    };
    return documentOf([node('sub', { type: 'subprocess', data: { process } })]);
  }

  it('compara os blocos do subprocesso aberto', () => {
    const changes = changesOf({
      document: inside('Antes'),
      proposed: inside('Depois'),
      levelPath: ['sub'],
    });

    expect(changes).toEqual([
      {
        block: 'Bloco i',
        subject: 'Responsável',
        before: 'Antes',
        after: 'Depois',
      },
    ]);
  });

  it('não mostra nada quando o nível aberto falta num dos lados', () => {
    const flat = documentOf([node('sub')]);

    expect(
      changesOf({ document: inside('A'), proposed: flat, levelPath: ['sub'] }),
    ).toEqual([]);
    expect(
      changesOf({ document: flat, proposed: inside('A'), levelPath: ['sub'] }),
    ).toEqual([]);
  });

  it('deixa de fora o bloco que é novo e põe na frente o que saiu', () => {
    const changes = changesOf({
      document: documentOf([
        node('fica', { data: { label: 'Fica', role: 'A' } }),
        node('saiu', { data: { label: 'Saiu', role: 'A' } }),
      ]),
      proposed: documentOf([
        node('fica', { data: { label: 'Fica', role: 'B' } }),
        node('novo', { data: { role: 'B' } }),
      ]),
    });

    expect(changes).toEqual([
      {
        block: 'Saiu',
        subject: 'Bloco',
        before: 'No processo',
        after: 'Removido',
      },
      { block: 'Fica', subject: 'Responsável', before: 'A', after: 'B' },
    ]);
  });

  it('mostra o nome, o desfecho, a atividade e as entradas que mudam', () => {
    const input = (key: string, expression: string) => ({
      id: key,
      key,
      expression,
    });
    const changes = changesOf({
      document: documentOf([
        node('a', { data: { label: 'Fim' } }),
        node('b', {
          data: { label: 'Reservar', inputMappings: [input('sala', '"1"')] },
        }),
      ]),
      proposed: documentOf([
        node('a', { data: { label: 'Encerrado', outcome: 'rejected' } }),
        node('b', {
          data: {
            label: 'Reservar',
            activityType: 'sala.reservar.v1',
            inputMappings: [input('dia', '"2"')],
          },
        }),
      ]),
    });

    expect(
      changes.map(({ subject, before, after }) => [subject, before, after]),
    ).toEqual([
      ['Nome', 'Fim', 'Encerrado'],
      ['Desfecho', 'Nenhum', 'Recusado'],
      ['Atividade', 'Nenhum', 'Atividade sala.reservar.v1'],
      ['Entrada sala', '"1"', 'Nenhum'],
      ['Entrada dia', 'Nenhum', '"2"'],
    ]);
  });

  it('não mostra nada quando a proposta é o próprio documento', () => {
    let read = 0;
    const counted = documentOf([node('a')]);

    const changes = proposalChanges({
      document: counted,
      proposed: counted,
      levelPath: [],
      responsibleText: () => String(read++),
      activityText: String,
    });

    expect(changes).toEqual([]);
  });

  it('não mostra nada quando a cópia do documento é igual', () => {
    const copy = () => documentOf([node('a'), node('b')], [edge('a', 'b')]);

    expect(changesOf({ document: copy(), proposed: copy() })).toEqual([]);
  });
});
