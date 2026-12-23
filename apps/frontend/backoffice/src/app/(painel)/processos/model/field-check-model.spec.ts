import type { StepField } from '@/shared/process/fields';

import { parseDocument, serializeDocument } from './draft';
import { asSubfield } from './group-fields';
import { readStepFields } from './step-field-reading';
import { reviewStepFields } from './step-field-review';
import { newStepField, updateStepField } from './step-fields';
import { block } from './test-graph';

const CHECK = {
  connectionId: 'conn-1',
  path: '/cnpj/v1/{valor}',
  message: 'CNPJ não encontrado.',
  whenUnavailable: 'allow',
} as const;

function checked(id: string): StepField {
  return { id, label: id, type: 'text', required: false, check: CHECK };
}

function review(fields: readonly StepField[]) {
  return reviewStepFields({ fields, issues: [], nodeId: 'step' });
}

function changed(patch: Partial<StepField>): StepField | undefined {
  const graph = {
    nodes: [
      block({
        id: 'step',
        type: 'human-task',
        data: { label: 'Pedido', fields: [checked('a')] },
      }),
    ],
    edges: [],
  };
  const after = updateStepField({
    graph,
    nodeId: 'step',
    fieldId: 'a',
    patch,
  });
  return after.nodes[0].data.fields?.[0];
}

describe('conferência por API no desenho', () => {
  it('fica no campo de texto e sai ao trocar o tipo', () => {
    expect(changed({ required: true })?.check).toEqual(CHECK);
    expect(changed({ type: 'number' })?.check).toBeUndefined();
  });

  it('não passa ao subcampo nem ao campo novo', () => {
    expect(asSubfield(checked('a')).check).toBeUndefined();
    const fresh = newStepField({ id: 'n', label: 'N', type: 'text' });
    expect(fresh.check).toBeUndefined();
  });

  it('é lida do rascunho mesmo pela metade, e só no texto', () => {
    const [text, number] = readStepFields([
      { id: 'a', label: 'A', type: 'text', check: { path: '/x' } },
      { id: 'b', label: 'B', type: 'number', check: CHECK },
    ]);

    expect(text.check).toEqual({
      connectionId: '',
      path: '/x',
      message: '',
      whenUnavailable: 'allow',
    });
    expect(number.check).toBeUndefined();
  });

  it('volta igual do rascunho salvo e, desligada, nem escreve a chave', () => {
    const graph = (fields: readonly StepField[]) => ({
      nodes: [
        block({
          id: 'step',
          type: 'human-task' as const,
          data: { label: 'Pedido', fields },
        }),
      ],
      edges: [],
    });
    const document = (fields: readonly StepField[]) =>
      serializeDocument({ version: 2, lanes: [], graph: graph(fields) });

    const reopened = parseDocument(document([checked('a')]));
    const off = changed({ check: undefined }) as StepField;

    expect(JSON.stringify(reopened)).toContain(JSON.stringify(CHECK));
    expect(document([off])).not.toContain('"check"');
  });

  it('aponta conexão, caminho e mensagem que faltam', () => {
    const [broken] = review([
      {
        ...checked('a'),
        check: { ...CHECK, connectionId: '', path: '/x', message: ' ' },
      },
    ]);

    expect(broken.check).toEqual({
      connection: true,
      path: true,
      message: true,
      excess: false,
    });
    expect(broken.needsReview).toBe(true);
  });

  it('aponta do sexto campo conferido em diante', () => {
    const fields = ['a', 'b', 'c', 'd', 'e', 'f'].map(checked);

    const excess = review(fields).map(({ check }) => check?.excess);

    expect(excess).toEqual([false, false, false, false, false, true]);
  });
});
