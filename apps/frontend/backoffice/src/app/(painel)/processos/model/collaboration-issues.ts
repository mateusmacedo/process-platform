import type { FlowEndMember, PartnerMember } from './collaboration';
import { declarationIssues, type ProcessIssue } from './issues';

export interface ElementIssuesParams {
  readonly issues: readonly ProcessIssue[];
  /** O participante ou o fluxo. */
  readonly id: string;
}

export interface MemberIssuesParams extends ElementIssuesParams {
  readonly member: FlowEndMember | PartnerMember;
}

const MEMBERS: readonly (FlowEndMember | PartnerMember)[] = [
  'sourceRef',
  'targetRef',
  'partnerEntityRefs',
  'partnerRoleRefs',
];

/**
 * Os problemas de um membro do participante ou do fluxo.
 *
 * WHY: a chave do problema é o contrato com o `process` (`<código>:<id>:<membro>`), e só ela diz de qual das duas
 * pontas ele é: o código e o id se repetem.
 */
export function memberIssues({
  issues,
  id,
  member,
}: MemberIssuesParams): readonly ProcessIssue[] {
  return declarationIssues(issues, id).filter(({ key }) =>
    `${key}:`.includes(`:${id}:${member}:`),
  );
}

/** Os problemas do participante ou do fluxo inteiro, sem os que são de um membro dele. */
export function wholeIssues({
  issues,
  id,
}: ElementIssuesParams): readonly ProcessIssue[] {
  const ofMembers = new Set(
    MEMBERS.flatMap((member) => memberIssues({ issues, id, member })),
  );
  return declarationIssues(issues, id).filter((issue) => !ofMembers.has(issue));
}

const USES_LIMIT_KEY = 'version-uses-limit';

/** O problema de uma versão com conexões e parceiros demais, que é do processo inteiro e se resolve nos parceiros. */
export function usesLimitIssues(
  issues: readonly ProcessIssue[],
): readonly ProcessIssue[] {
  return issues.filter(({ key }) => key === USES_LIMIT_KEY);
}
