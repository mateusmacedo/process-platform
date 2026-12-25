import { collaborationIds } from '../model/collaboration';
import type { Declarations } from '../model/declarations';
import { declaredOfType, EVENT_DEFINITION_TYPES } from '../model/event-types';
import { isDeclarationIssue, type ProcessIssue } from '../model/issues';

export const ITEMS_TAB = 'items';
export const COLLABORATION_TAB = 'collaboration';

interface TabOfItemParams {
  readonly declarations: Declarations;
  /** O id da definição a que o problema se refere ou, num campo da estrutura, `<id>.<campo>`. */
  readonly itemId: string | undefined;
}

function tabOfItem({ declarations, itemId }: TabOfItemParams): string {
  if (itemId === undefined) {
    return ITEMS_TAB;
  }
  if (collaborationIds(declarations.collaboration).includes(itemId)) {
    return COLLABORATION_TAB;
  }
  for (const type of EVENT_DEFINITION_TYPES) {
    const reusable = declarations.eventDefinitions.filter(
      (definition) => definition.type === type,
    );
    const definitions = [...declaredOfType(declarations, type), ...reusable];
    if (definitions.some((definition) => definition.id === itemId)) {
      return type;
    }
  }
  return ITEMS_TAB;
}

export interface OpeningTabParams {
  readonly declarations: Declarations;
  readonly issues: readonly ProcessIssue[];
  /** O problema que a pessoa escolheu ver; sem ele, valem todos os das definições. */
  readonly issue?: ProcessIssue;
}

/** A aba em que as definições abrem: a do problema escolhido, ou a única que tem problemas, ou a primeira. */
export function openingTab({
  declarations,
  issues,
  issue,
}: OpeningTabParams): string {
  const shown =
    issue === undefined ? issues.filter(isDeclarationIssue) : [issue];
  const tabs = new Set(
    shown.map(({ itemId }) => tabOfItem({ declarations, itemId })),
  );
  const [first = ITEMS_TAB, ...others] = tabs;
  return others.length === 0 ? first : ITEMS_TAB;
}
