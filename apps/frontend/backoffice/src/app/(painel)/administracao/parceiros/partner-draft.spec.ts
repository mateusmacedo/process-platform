import { fakePartner } from '@/shared/api/partner-api-fake';
import {
  PARTNER_DESCRIPTION_MAX_LENGTH,
  PARTNER_NAME_MAX_LENGTH,
} from '@/shared/api/partner-contract';

import {
  hasProblem,
  partnerDraftOf,
  partnerDraftProblems,
  tidyPartnerDraft,
} from './partner-draft';

const DRAFT = { type: 'entity', name: 'Aurora', description: '' } as const;

describe('partnerDraftOf', () => {
  it('começa vazio, como empresa, para um parceiro novo', () => {
    expect(partnerDraftOf(null)).toEqual({
      type: 'entity',
      name: '',
      description: '',
    });
  });

  it('traz os valores do parceiro, com a descrição que falta vazia', () => {
    expect(
      partnerDraftOf(fakePartner({ type: 'role', name: 'Banco' })),
    ).toEqual({ type: 'role', name: 'Banco', description: '' });
  });
});

describe('tidyPartnerDraft', () => {
  it('tira os espaços das pontas do nome e da descrição', () => {
    expect(
      tidyPartnerDraft({ ...DRAFT, name: ' Aurora ', description: ' Papel ' }),
    ).toEqual({ type: 'entity', name: 'Aurora', description: 'Papel' });
  });
});

describe('partnerDraftProblems', () => {
  it('aceita um nome sem descrição', () => {
    expect(hasProblem(partnerDraftProblems(DRAFT))).toBe(false);
  });

  it('recusa o nome em branco e o longo demais', () => {
    const longName = 'a'.repeat(PARTNER_NAME_MAX_LENGTH + 1);

    expect(partnerDraftProblems({ ...DRAFT, name: '  ' }).name).toBe(
      'Informe o nome do parceiro.',
    );
    expect(partnerDraftProblems({ ...DRAFT, name: longName }).name).toBe(
      'O nome tem no máximo 80 caracteres.',
    );
  });

  it('recusa a descrição longa demais', () => {
    const problems = partnerDraftProblems({
      ...DRAFT,
      description: 'a'.repeat(PARTNER_DESCRIPTION_MAX_LENGTH + 1),
    });

    expect(problems.description).toBe(
      'A descrição tem no máximo 2000 caracteres.',
    );
    expect(hasProblem(problems)).toBe(true);
  });
});
