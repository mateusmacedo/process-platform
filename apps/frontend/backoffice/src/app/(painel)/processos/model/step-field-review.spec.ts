import type { StepField } from '@/shared/process/fields';

import type { ProcessIssue } from './issues';
import { reviewStepFields } from './step-field-review';

const amount: StepField = {
  id: 'f-valor',
  label: 'Valor',
  type: 'number',
  required: true,
};

function issueWith(key: string): ProcessIssue {
  return { key, nodeId: 'step', severity: 'error', message: 'Confira.' };
}

interface ReviewParams {
  readonly fields: readonly StepField[];
  readonly issues?: readonly ProcessIssue[];
}

function reviewOf({ fields, issues = [] }: Readonly<ReviewParams>) {
  return reviewStepFields({ fields, issues, nodeId: 'step' });
}

describe('reviewStepFields', () => {
  it('não pede conferência do campo completo e sem problema apontado', () => {
    const reviews = reviewOf({ fields: [amount] });

    expect(reviews).toEqual([
      {
        field: amount,
        position: 1,
        name: null,
        lacksOptions: false,
        lacksFileTypes: false,
        badFileSize: false,
        needsReview: false,
      },
    ]);
  });

  it('pede conferência do campo sem nome', () => {
    const reviews = reviewOf({ fields: [{ ...amount, label: ' ' }] });

    expect(reviews[0]).toMatchObject({ name: 'blank', needsReview: true });
  });

  it('pede conferência só do campo que repete o nome de um anterior', () => {
    const repeated = { ...amount, id: 'f-outro', label: 'valor' };

    const reviews = reviewOf({ fields: [amount, repeated] });

    expect(reviews.map((review) => review.needsReview)).toEqual([false, true]);
    expect(reviews[1]).toMatchObject({ position: 2, name: 'repeated' });
  });

  it('pede conferência da lista de opções sem nenhuma opção escrita', () => {
    const empty: StepField = { ...amount, type: 'choice', options: [' '] };

    const reviews = reviewOf({ fields: [empty] });

    expect(reviews[0]).toMatchObject({
      lacksOptions: true,
      lacksFileTypes: false,
      badFileSize: false,
      needsReview: true,
    });
  });

  it.each(['field-initial:step:f-valor', 'for-each-list-field:f-valor:step'])(
    'marca o campo pelo problema que a validação aponta com a chave %s',
    (key) => {
      const reviews = reviewOf({ fields: [amount], issues: [issueWith(key)] });

      expect(reviews[0]).toMatchObject({ name: null, needsReview: true });
    },
  );

  it.each([
    ['de outro campo', 'field-initial:step:f-origem'],
    ['do mesmo campo em outro bloco', 'field-initial:other:f-valor'],
    ['de outro bloco com o campo antes', 'for-each-list-field:f-valor:other'],
    ['do bloco, sem campo', 'no-input:step'],
  ])('não marca o campo pelo problema %s', (_, key) => {
    const reviews = reviewOf({ fields: [amount], issues: [issueWith(key)] });

    expect(reviews[0]?.needsReview).toBe(false);
  });
});
