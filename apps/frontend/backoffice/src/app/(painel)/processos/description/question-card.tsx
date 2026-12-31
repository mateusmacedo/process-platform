import { CButton, CFormInput } from '@coreui/react';
import { type SubmitEvent, useEffect, useId, useState } from 'react';

import type { SuggestionQuestion } from '@/shared/api/assistance-contract';

const TYPING_TAGS: ReadonlySet<string> = new Set([
  'INPUT',
  'TEXTAREA',
  'SELECT',
]);

export interface QuestionCardProps {
  readonly question: SuggestionQuestion;
  readonly number: number;
  readonly total: number;
  readonly onAnswer: (answer: string) => void;
}

/** Uma pergunta de lacuna por vez, com as opções e a resposta livre. */
export function QuestionCard({
  question,
  number,
  total,
  onAnswer,
}: Readonly<QuestionCardProps>) {
  const inputId = useId();
  const [free, setFree] = useState('');

  useEffect(() => {
    if (!TYPING_TAGS.has(document.activeElement?.tagName ?? '')) {
      document.getElementById(inputId)?.focus();
    }
  }, [inputId]);

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (free.trim() !== '') {
      onAnswer(free.trim());
    }
  }

  return (
    <section aria-label="Pergunta" className="mb-2">
      <p className="small text-body-secondary mb-1">{`${number} de ${total}`}</p>
      <p className="mb-1">{question.question}</p>
      <div className="d-flex flex-wrap gap-2 mb-2">
        {question.options.map((option) => (
          <CButton
            key={option}
            type="button"
            size="sm"
            color="secondary"
            variant="outline"
            onClick={() => onAnswer(option)}
          >
            {option}
          </CButton>
        ))}
      </div>
      <form onSubmit={submit} className="d-flex gap-2 align-items-end">
        <CFormInput
          id={inputId}
          size="sm"
          label="Outra resposta"
          value={free}
          onChange={(event) => setFree(event.target.value)}
        />
        <CButton type="submit" size="sm" color="primary" variant="outline">
          Responder
        </CButton>
      </form>
    </section>
  );
}
