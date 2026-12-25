import {
  PARTNER_DESCRIPTION_MAX_LENGTH,
  PARTNER_NAME_MAX_LENGTH,
  type PartnerData,
  type PartnerType,
} from '@/shared/api/partner-contract';

/** O que o formulário guarda enquanto a pessoa digita. */
export interface PartnerDraft {
  readonly type: PartnerType;
  readonly name: string;
  readonly description: string;
}

/** O motivo de cada campo recusado, por nome de campo. */
export type PartnerProblems = Readonly<
  Partial<Record<keyof PartnerDraft, string>>
>;

/** O formulário do parceiro a editar ou, sem ele, o de um novo. */
export function partnerDraftOf(partner: PartnerData | null): PartnerDraft {
  if (partner === null) {
    return { type: 'entity', name: '', description: '' };
  }
  return {
    type: partner.type,
    name: partner.name,
    description: partner.description ?? '',
  };
}

/** O formulário como vai para o serviço: sem espaços nas pontas. */
export function tidyPartnerDraft(draft: PartnerDraft): PartnerDraft {
  return {
    type: draft.type,
    name: draft.name.trim(),
    description: draft.description.trim(),
  };
}

function nameProblem(name: string): string | undefined {
  if (name === '') {
    return 'Informe o nome do parceiro.';
  }
  return name.length > PARTNER_NAME_MAX_LENGTH
    ? `O nome tem no máximo ${PARTNER_NAME_MAX_LENGTH} caracteres.`
    : undefined;
}

function descriptionProblem(description: string): string | undefined {
  return description.length > PARTNER_DESCRIPTION_MAX_LENGTH
    ? `A descrição tem no máximo ${PARTNER_DESCRIPTION_MAX_LENGTH} caracteres.`
    : undefined;
}

/** O que o formulário já sabe recusar sem perguntar ao serviço; o nome repetido é dele. */
export function partnerDraftProblems(draft: PartnerDraft): PartnerProblems {
  const { name, description } = tidyPartnerDraft(draft);
  return {
    name: nameProblem(name),
    description: descriptionProblem(description),
  };
}

export function hasProblem(problems: PartnerProblems): boolean {
  return Object.values(problems).some((problem) => problem !== undefined);
}
