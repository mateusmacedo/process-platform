import type { BlockData, GraphEdge, GraphNode } from '../../model/blocks';
import type { ProcessDocument } from '../../model/document';
import { OUTCOMES } from '../../model/fields';
import { graphAt } from '../../model/subprocess';

export interface ProposalChange {
  readonly key: string;
  /** O nome do bloco que a proposta altera. */
  readonly block: string;
  readonly subject: string;
  readonly before: string;
  readonly after: string;
  /** O bloco sai do processo. */
  readonly removal?: boolean;
}

export interface ProposalChangesParams {
  readonly document: ProcessDocument;
  readonly proposed: ProcessDocument;
  readonly levelPath: readonly string[];
  /** Quem assume o bloco, por extenso. */
  readonly responsibleText: (data: BlockData) => string;
  /** O nome da atividade no catálogo. */
  readonly activityText: (activityType: string) => string;
}

interface NodeChange
  extends Pick<ProposalChangesParams, 'responsibleText' | 'activityText'> {
  readonly before: GraphNode;
  readonly after: GraphNode;
}

interface Difference {
  readonly subject: string;
  readonly before: string;
  readonly after: string;
}

const NONE = 'Nenhum';

function listed(items: readonly { readonly label: string }[] = []): string {
  return items.map((item) => item.label).join(', ') || NONE;
}

function defaultBranchName(data: BlockData): string {
  const branch = data.branches?.find(
    (item) => item.id === data.defaultBranchId,
  );
  return branch?.label ?? NONE;
}

function branchDifferences({ before, after }: NodeChange): Difference[] {
  const earlier = before.data.branches ?? [];
  const later = after.data.branches ?? [];
  const changed: Difference[] = [
    {
      subject: 'Ramos',
      before: listed(earlier),
      after: listed(later),
    },
    {
      subject: 'Ramo padrão',
      before: defaultBranchName(before.data),
      after: defaultBranchName(after.data),
    },
  ];
  for (const branch of later) {
    const old = earlier.find((item) => item.id === branch.id);
    if (old !== undefined) {
      changed.push({
        subject: `Condição do ramo ${branch.label}`,
        before: old.condition || 'Sem condição',
        after: branch.condition || 'Sem condição',
      });
    }
  }
  return changed;
}

function fieldDifferences({ before, after }: NodeChange): Difference[] {
  const earlier = before.data.fields ?? [];
  const later = after.data.fields ?? [];
  const changed: Difference[] = [
    {
      subject: 'Campos do formulário',
      before: listed(earlier),
      after: listed(later),
    },
  ];
  for (const field of later) {
    const old = earlier.find((item) => item.id === field.id);
    if (old !== undefined) {
      changed.push({
        subject: `Regra de exibição do campo ${field.label}`,
        before: old.visibleWhen || 'Sempre visível',
        after: field.visibleWhen || 'Sempre visível',
      });
    }
  }
  return changed;
}

function outcomeName({ outcome, outcomeLabel }: BlockData): string {
  const named = OUTCOMES.find((option) => option.value === outcome);
  return outcomeLabel || named?.label || NONE;
}

function inputDifferences({ before, after }: NodeChange): Difference[] {
  const earlier = before.data.inputMappings ?? [];
  const later = after.data.inputMappings ?? [];
  const keys = new Set([...earlier, ...later].map((item) => item.key));
  const written = (mappings: typeof later, key: string) =>
    mappings.find((item) => item.key === key)?.expression || NONE;
  return [...keys].map((key) => ({
    subject: `Entrada ${key}`,
    before: written(earlier, key),
    after: written(later, key),
  }));
}

function contentDifferences(change: NodeChange): Difference[] {
  const { before, after, activityText } = change;
  const activityName = ({ activityType }: BlockData) =>
    activityType ? activityText(activityType) : NONE;
  return [
    { subject: 'Nome', before: before.data.label, after: after.data.label },
    {
      subject: 'Desfecho',
      before: outcomeName(before.data),
      after: outcomeName(after.data),
    },
    {
      subject: 'Atividade',
      before: activityName(before.data),
      after: activityName(after.data),
    },
    ...inputDifferences(change),
  ];
}

function nodeDifferences(change: NodeChange): Difference[] {
  const { before, after, responsibleText } = change;
  const responsible: Difference = {
    subject: 'Responsável',
    before: responsibleText(before.data),
    after: responsibleText(after.data),
  };
  return [
    ...contentDifferences(change),
    ...branchDifferences(change),
    ...fieldDifferences(change),
    responsible,
  ];
}

interface Connections {
  readonly node: GraphNode;
  readonly edges: readonly GraphEdge[];
  readonly nodes: readonly GraphNode[];
}

function targetsByPort({ node, edges, nodes }: Connections) {
  const targets = new Map<string, string[]>();
  for (const edge of edges) {
    if (edge.source !== node.id) {
      continue;
    }
    const port = edge.sourceHandle ?? '';
    const target = nodes.find((item) => item.id === edge.target);
    const names = targets.get(port) ?? [];
    targets.set(port, [...names, target?.data.label ?? edge.target]);
  }
  return targets;
}

interface Rewiring {
  readonly before: Connections;
  readonly after: Connections;
}

function connectionDifferences({ before, after }: Rewiring): Difference[] {
  const earlier = targetsByPort(before);
  const later = targetsByPort(after);
  const ports = new Set([...earlier.keys(), ...later.keys()]);
  return [...ports].map((port) => {
    const branch = after.node.data.branches?.find((item) => item.id === port);
    return {
      subject: branch ? `Ligação do ramo ${branch.label}` : 'Ligação',
      before: earlier.get(port)?.join(', ') ?? NONE,
      after: later.get(port)?.join(', ') ?? NONE,
    };
  });
}

/** O antes e o depois do que a proposta altera nos blocos que já existiam; o que é novo não entra. */
export function proposalChanges({
  document,
  proposed,
  levelPath,
  responsibleText,
  activityText,
}: ProposalChangesParams): readonly ProposalChange[] {
  if (document === proposed) {
    return [];
  }
  const earlier = graphAt({ root: document.graph, path: levelPath });
  const later = graphAt({ root: proposed.graph, path: levelPath });
  if (earlier === undefined || later === undefined) {
    return [];
  }
  const removals: ProposalChange[] = [];
  const changes: ProposalChange[] = [];
  for (const before of earlier.nodes) {
    const after = later.nodes.find((node) => node.id === before.id);
    if (after === undefined) {
      removals.push({
        key: `${before.id}:removal`,
        block: before.data.label,
        subject: 'Bloco',
        before: 'No processo',
        after: 'Removido',
        removal: true,
      });
      continue;
    }
    const differences = [
      ...nodeDifferences({ before, after, responsibleText, activityText }),
      ...connectionDifferences({
        before: { node: before, edges: earlier.edges, nodes: earlier.nodes },
        after: { node: after, edges: later.edges, nodes: later.nodes },
      }),
    ];
    for (const difference of differences) {
      if (difference.before !== difference.after) {
        changes.push({
          ...difference,
          key: `${before.id}:${difference.subject}`,
          block: before.data.label,
        });
      }
    }
  }
  return [...removals, ...changes];
}
