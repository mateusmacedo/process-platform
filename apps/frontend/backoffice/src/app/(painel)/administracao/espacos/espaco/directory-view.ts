import {
  displayNameOf,
  type GroupKind,
  type WorkspaceDetails,
  type WorkspaceGroup,
  type WorkspaceMember,
} from '@/shared/api/access-contract';
import { GROUP_KIND_LABELS } from '@/shared/api/access-group-labels';

/** O que muda na frase conforme o tipo: o artigo, a concordância e a lista vazia. */
interface KindGrammar {
  readonly withArticle: string;
  readonly toThis: string;
  readonly saved: string;
  readonly deleted: string;
  readonly none: string;
}

const KIND_GRAMMAR: Readonly<Record<GroupKind, KindGrammar>> = {
  group: {
    withArticle: 'o grupo',
    toThis: 'a este grupo',
    saved: 'salvo',
    deleted: 'excluído',
    none: 'Nenhum grupo.',
  },
  position: {
    withArticle: 'o cargo',
    toThis: 'a este cargo',
    saved: 'salvo',
    deleted: 'excluído',
    none: 'Nenhum cargo.',
  },
  unit: {
    withArticle: 'a unidade',
    toThis: 'a esta unidade',
    saved: 'salva',
    deleted: 'excluída',
    none: 'Nenhuma unidade.',
  },
};

export function noneText(kind: GroupKind): string {
  return KIND_GRAMMAR[kind].none;
}

export function withArticle(kind: GroupKind): string {
  return KIND_GRAMMAR[kind].withArticle;
}

export function toThisText(kind: GroupKind): string {
  return KIND_GRAMMAR[kind].toThis;
}

export function savedText(group: WorkspaceGroup): string {
  const { singular } = GROUP_KIND_LABELS[group.kind];
  return `${singular} "${group.name}" ${KIND_GRAMMAR[group.kind].saved}.`;
}

export function deletedText(group: WorkspaceGroup): string {
  const { singular } = GROUP_KIND_LABELS[group.kind];
  return `${singular} "${group.name}" ${KIND_GRAMMAR[group.kind].deleted}.`;
}

function byText(left: string, right: string): number {
  return left.localeCompare(right, 'pt-BR');
}

/** Os membros em ordem de nome de tela; o `access` os devolve sem ordem garantida. */
export function membersByName(
  members: readonly WorkspaceMember[],
): WorkspaceMember[] {
  return [...members].sort((left, right) =>
    byText(displayNameOf(left), displayNameOf(right)),
  );
}

export interface GroupsOfKindParams {
  readonly workspace: WorkspaceDetails;
  readonly kind: GroupKind;
}

/** Os agrupamentos de um tipo, em ordem de nome. */
export function groupsOfKind({
  workspace,
  kind,
}: GroupsOfKindParams): WorkspaceGroup[] {
  const groups = workspace.groups.filter((group) => group.kind === kind);
  return groups.sort((left, right) => byText(left.name, right.name));
}

export interface GroupPeopleParams {
  readonly workspace: WorkspaceDetails;
  readonly group: WorkspaceGroup;
}

/** Quantas pessoas o agrupamento tem e o nome delas; quem saiu do espaço depois da leitura não conta. */
export function groupPeopleText({
  workspace,
  group,
}: GroupPeopleParams): string {
  const people = workspace.members.filter((member) =>
    group.members.includes(member.personId),
  );
  if (people.length === 0) {
    return 'Ninguém ainda.';
  }
  const names = membersByName(people).map(displayNameOf).join(', ');
  return people.length === 1
    ? `1 pessoa: ${names}`
    : `${people.length} pessoas: ${names}`;
}
