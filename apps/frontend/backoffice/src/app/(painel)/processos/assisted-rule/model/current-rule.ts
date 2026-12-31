import { deadlinePropertyOf } from '../../description/model/materialize-deadlines';
import type { DataSources } from '../../description/model/offered-data';
import type { GraphNode } from '../../model/blocks';
import { readCondition, readPresence } from '../../model/condition-builder';
import { STEPS_ROOT } from '../../model/expression-roots';
import { readFieldRule } from '../../model/field-visibility-rule';
import { formatDuration } from '../../model/fields';
import { graphAt } from '../../model/subprocess';
import type { RuleLocation } from './rule-target';

/** Como a regra que o elemento já tem se apresenta à assistência. */
export type CurrentRule =
  | {
      readonly kind: 'editable';
      /** A condição ou a regra como gravada, ou o prazo como `2 dias`; vazio quando o elemento não tem. */
      readonly text: string;
    }
  | {
      /** Escrita à mão: a ação não aparece, e a tela mostra o original com a limitação. */
      readonly kind: 'advanced';
      readonly text: string;
    }
  | { readonly kind: 'default-branch' };

interface WrittenRule {
  readonly text: string;
  /** Se o painel lê o texto. */
  readonly simple: boolean;
}

interface Element {
  readonly node: GraphNode;
  /** O ramo ou o campo. */
  readonly id: string;
}

function written({ text, simple }: WrittenRule): CurrentRule {
  return { kind: simple || text === '' ? 'editable' : 'advanced', text };
}

function branchRule({ node, id }: Element): CurrentRule | undefined {
  const branch = node.data.branches?.find((item) => item.id === id);
  if (branch === undefined) {
    return undefined;
  }
  if (node.data.defaultBranchId === id) {
    return { kind: 'default-branch' };
  }
  const text = branch.condition ?? '';
  const simple =
    readCondition(text) !== undefined ||
    readPresence({ expression: text, root: STEPS_ROOT }) !== undefined;
  return written({ text, simple });
}

function fieldRule({ node, id }: Element): CurrentRule | undefined {
  const field = node.data.fields?.find((item) => item.id === id);
  if (field === undefined) {
    return undefined;
  }
  const text = field.visibleWhen ?? '';
  return written({ text, simple: readFieldRule(text) !== undefined });
}

function deadlineRule(node: GraphNode): CurrentRule | undefined {
  const property = deadlinePropertyOf(node);
  if (property === undefined) {
    return undefined;
  }
  const duration = node.data[property];
  const text = duration === undefined ? '' : formatDuration(duration);
  return { kind: 'editable', text };
}

/** `undefined` quando o elemento não existe no nível. */
export function currentRule(
  location: RuleLocation & DataSources,
): CurrentRule | undefined {
  const { document, levelPath, target } = location;
  const level = graphAt({ root: document.graph, path: levelPath });
  const node = level?.nodes.find((candidate) => candidate.id === target.nodeId);
  if (node === undefined) {
    return undefined;
  }
  if (target.kind === 'branch') {
    return branchRule({ node, id: target.branchId });
  }
  if (target.kind === 'field') {
    return fieldRule({ node, id: target.fieldId });
  }
  return deadlineRule(node);
}
