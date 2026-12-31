import type { ValidationAnswer } from '../process-service/world';

interface DraftNode {
  readonly id: string;
  readonly data: {
    readonly label?: string;
    readonly candidates?: readonly unknown[];
  };
}

interface DraftDocument {
  readonly graph: { readonly nodes: readonly DraftNode[] };
}

/** Acusa cada bloco que ninguém pode assumir (`candidates: []`), sem repetir o resto da regra do serviço. */
export const pendingAssignees: ValidationAnswer = (document) => {
  const { graph } = document as unknown as DraftDocument;
  const issues = graph.nodes
    .filter((node) => node.data.candidates?.length === 0)
    .map((node) => ({
      severity: 'error' as const,
      code: 'missing_candidates',
      nodeId: node.id,
      message: `${node.data.label}: indique ao menos um candidato.`,
    }));
  return { issues, levels: [] };
};
