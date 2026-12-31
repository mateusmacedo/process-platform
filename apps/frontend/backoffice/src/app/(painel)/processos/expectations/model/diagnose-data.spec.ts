import type { ValidationIssue } from '@/shared/api/process-contract';
import type { BlockData } from '../../model/blocks';
import type { ProcessDocument } from '../../model/document';
import { BROKEN, referenceDocument } from '../reference-flow.spec.fixture';
import { diagnoseData, swapReference } from './diagnose-data';

const ISSUE: ValidationIssue = {
  key: 'unknown_data:alcada:alto',
  code: 'rule-condition',
  severity: 'error',
  nodeId: 'alcada',
  itemId: 'alto',
  field: 'branches',
  message: 'O dado citado não existe.',
};

function withSecondAmount(document: ProcessDocument): ProcessDocument {
  const second = {
    id: 'f-frete',
    key: 'frete',
    label: 'Frete',
    type: 'number',
    required: false,
  };
  const nodes = document.graph.nodes.map((node) =>
    node.id === 'pedir'
      ? {
          ...node,
          data: {
            ...node.data,
            fields: [
              ...(node.data.fields ?? []),
              second,
            ] as BlockData['fields'],
          },
        }
      : node,
  );
  return { ...document, graph: { ...document.graph, nodes } };
}

describe('diagnoseData', () => {
  it('localiza o ramo e propõe o único dado de tipo compatível', () => {
    const diagnosis = diagnoseData({
      document: referenceDocument(BROKEN),
      issues: [ISSUE],
    });

    expect(diagnosis).toMatchObject({
      nodeId: 'alcada',
      branchId: 'alto',
      message: ISSUE.message,
      candidates: [{ nodeId: 'pedir', dataKey: 'valor', label: 'Valor' }],
    });
  });

  it('deixa a pessoa escolher quando há mais de um candidato', () => {
    const diagnosis = diagnoseData({
      document: withSecondAmount(referenceDocument(BROKEN)),
      issues: [ISSUE],
    });

    expect(diagnosis?.candidates.map((item) => item.dataKey)).toEqual([
      'valor',
      'frete',
    ]);
  });

  it('oferece a caixa de seleção para a condição de sim ou não', () => {
    const diagnosis = diagnoseData({
      document: referenceDocument('etapas.pedido.pressa == true'),
      issues: [ISSUE],
    });

    expect(diagnosis?.candidates.map((item) => item.dataKey)).toEqual([
      'urgente',
    ]);
  });

  it('não diagnostica um desenho sem problema de dado', () => {
    expect(
      diagnoseData({ document: referenceDocument(), issues: [] }),
    ).toBeNull();
  });
});

describe('swapReference', () => {
  it('troca só a referência da condição', () => {
    const document = referenceDocument(BROKEN);
    const diagnosis = diagnoseData({ document, issues: [ISSUE] });
    const candidate = diagnosis?.candidates[0];
    if (!diagnosis || !candidate) {
      throw new Error('sem diagnóstico');
    }

    const swapped = swapReference({ document, diagnosis, candidate });

    expect(swapped).toEqual(referenceDocument());
  });
});
