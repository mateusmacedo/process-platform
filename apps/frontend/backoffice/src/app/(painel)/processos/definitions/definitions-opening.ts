import { collaborationIds } from '../model/collaboration';
import { correlationIds } from '../model/correlation';
import type { Declarations } from '../model/declarations';
import { declaredOfType, EVENT_DEFINITION_TYPES } from '../model/event-types';
import { interfaceIds } from '../model/interfaces';
import {
  declarationIssues,
  isDeclarationIssue,
  isOfferedInterfacesIssue,
  type ProcessIssue,
} from '../model/issues';
import { contractIds } from '../model/service-contracts';

export const ITEMS_TAB = 'items';
export const COLLABORATION_TAB = 'collaboration';
export const INTERFACES_TAB = 'interfaces';
export const CORRELATION_TAB = 'correlation';

interface TabOfIssueParams {
  readonly declarations: Declarations;
  readonly issue: ProcessIssue;
}

/** O problema é de uma propriedade, de uma chave ou de uma assinatura, ou de uma linha delas (`<id>.<item>`). */
function isCorrelationIssue({
  declarations,
  issue,
}: TabOfIssueParams): boolean {
  return correlationIds(declarations).some(
    (id) => declarationIssues([issue], id).length > 0,
  );
}

/** NOTE: o `itemId` é o id da definição a que o problema se refere ou, num campo da estrutura, `<id>.<campo>`. */
function tabOfIssue({ declarations, issue }: TabOfIssueParams): string {
  if (isOfferedInterfacesIssue(issue)) {
    return INTERFACES_TAB;
  }
  const { itemId } = issue;
  if (itemId === undefined) {
    return ITEMS_TAB;
  }
  if (collaborationIds(declarations.collaboration).includes(itemId)) {
    return COLLABORATION_TAB;
  }
  const services = [
    ...interfaceIds(declarations),
    ...declarations.supportedInterfaceRefs,
    ...contractIds(declarations),
  ];
  if (services.includes(itemId)) {
    return INTERFACES_TAB;
  }
  if (isCorrelationIssue({ declarations, issue })) {
    return CORRELATION_TAB;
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
    shown.map((current) => tabOfIssue({ declarations, issue: current })),
  );
  const [first = ITEMS_TAB, ...others] = tabs;
  return others.length === 0 ? first : ITEMS_TAB;
}
