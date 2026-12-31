import { useMemo, useState } from 'react';

import type {
  SuggestionAnswer,
  SuggestionPart,
  SuggestionQuestion,
} from '@/shared/api/assistance-contract';
import { toPartContent } from '@/shared/api/assistance-contract-readers';

export interface QuestionRoundsParams {
  readonly parts: readonly SuggestionPart[];
  /** A resposta terminou inteira, e as perguntas dela podem ser feitas. */
  readonly ready: boolean;
  /** Recebe as respostas de todas as rodadas, quando a última pergunta é respondida. */
  readonly onComplete: (answers: readonly SuggestionAnswer[]) => void;
}

/** As perguntas de lacuna, uma por vez. */
export function useQuestionRounds({
  parts,
  ready,
  onComplete,
}: QuestionRoundsParams) {
  const [answers, setAnswers] = useState<readonly SuggestionAnswer[]>([]);
  const [round, setRound] = useState<readonly SuggestionAnswer[]>([]);
  const questions: readonly SuggestionQuestion[] = useMemo(
    () => parts.flatMap((part) => toPartContent(part.content).openQuestions),
    [parts],
  );
  const asking = ready && round.length < questions.length;
  const question = asking ? questions[round.length] : undefined;

  const answer = (given: string) => {
    if (question === undefined) {
      return;
    }
    const answered = [...round, { question: question.question, answer: given }];
    if (answered.length < questions.length) {
      setRound(answered);
      return;
    }
    const all = [...answers, ...answered];
    setAnswers(all);
    onComplete(all);
  };

  return {
    question,
    number: round.length + 1,
    count: questions.length,
    answer,
    answers,
    startOver: () => setAnswers([]),
    clearRound: () => setRound([]),
  };
}
