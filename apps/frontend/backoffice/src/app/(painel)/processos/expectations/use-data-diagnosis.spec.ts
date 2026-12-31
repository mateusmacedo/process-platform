import { renderHook, waitFor } from '@testing-library/react';
import { succeeded } from '@/shared/api/api-result';
import type { ValidationIssue } from '@/shared/api/process-contract';
import type { InnerProcess } from '../model/blocks';
import type { ProcessDocument } from '../model/document';
import { block } from '../model/test-graph';
import { documentOf } from '../workspace-test-kit';
import { referenceDocument } from './reference-flow.spec.fixture';
import { useDataDiagnosis } from './use-data-diagnosis';

const BROKEN = 'etapas.pedido.total > 1000';

const REFUSED: ValidationIssue = {
  key: 'rule-condition:alcada:alto',
  code: 'rule-condition',
  severity: 'error',
  nodeId: 'alcada',
  itemId: 'alto',
  field: 'branches',
  message: 'O dado citado não existe.',
};

const INSIDE: ValidationIssue = {
  key: 'inner-issues:sub:',
  code: 'inner-issues',
  severity: 'error',
  nodeId: 'sub',
  message: 'O subprocesso tem problemas.',
};

function withSubprocess(): ProcessDocument {
  const { graph } = referenceDocument(BROKEN);
  return documentOf({
    nodes: [
      block({
        id: 'sub',
        type: 'subprocess',
        data: { label: 'Compra interna', process: graph as InnerProcess },
      }),
    ],
    edges: [],
  }) as unknown as ProcessDocument;
}

describe('useDataDiagnosis', () => {
  it('lê o problema do subprocesso aberto no nível dele', async () => {
    const document = withSubprocess();
    const validator = async () =>
      succeeded({
        issues: [INSIDE],
        levels: [{ path: ['sub'], issues: [REFUSED] }],
      });

    const { result } = renderHook(() =>
      useDataDiagnosis({ validator, document, levelPath: ['sub'] }),
    );

    await waitFor(() => expect(result.current).not.toBeNull());
    expect(result.current).toMatchObject({
      nodeId: 'alcada',
      branchId: 'alto',
    });
  });

  it('não traz para o desenho principal o problema de dentro', async () => {
    const document = withSubprocess();
    const validator = vi.fn(async () =>
      succeeded({
        issues: [INSIDE],
        levels: [{ path: ['sub'], issues: [REFUSED] }],
      }),
    );

    const { result } = renderHook(() =>
      useDataDiagnosis({ validator, document, levelPath: [] }),
    );

    await waitFor(() => expect(validator).toHaveBeenCalled());
    expect(result.current).toBeNull();
  });
});
