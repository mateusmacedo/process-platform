import type { EditorChange } from '../description/use-apply-proposal';
import type { EditorDocument } from '../editor-document';

/** Só os dados dos blocos mudam numa regra; o resto do canvas, como a seleção, fica como está. */
export function withRuleData({
  current,
  proposed,
}: EditorChange): EditorDocument {
  const proposedData = new Map(
    proposed.graph.nodes.map((node) => [node.id, node.data]),
  );
  const nodes = current.graph.nodes.map((node) => {
    const data = proposedData.get(node.id);
    return data === undefined || data === node.data ? node : { ...node, data };
  });
  return { ...current, graph: { ...current.graph, nodes } };
}
