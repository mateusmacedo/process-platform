import { type ComponentType, useId, useState } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import type { ProcessIssue } from '../model/issues';
import { ExpressionInput } from './expression-input';
import type { KindTexts } from './timer-texts';

export interface TimeFieldProps {
  readonly text: string;
  readonly onType: (text: string) => void;
}

interface TimeInputProps {
  readonly texts: KindTexts;
  /** O tempo como o documento o guarda: em ISO 8601 ou numa expressão. */
  readonly text: string;
  /** Os campos do jeito de dizer escolhido: a data, a duração ou a repetição. */
  readonly Field: ComponentType<TimeFieldProps>;
  /** O tempo por extenso; `null` quando ele é uma expressão. */
  readonly reading: string | null;
  readonly issue: ProcessIssue | undefined;
  readonly onType: (text: string) => void;
}

/** O tempo por escrito: a expressão ou o texto em ISO 8601 que os campos não dizem sem perda. */
function WrittenTime({
  texts,
  text,
  reading,
  issue,
  onType,
}: Readonly<TimeInputProps>) {
  const { lead, expressionHelp, expressionExample } = texts;
  return (
    <>
      <ExpressionInput
        name="Expressão do tempo"
        label="Expressão do tempo"
        value={text}
        placeholder={expressionExample}
        issue={issue}
        onChange={onType}
      />
      <p className="form-text mb-2">
        {reading === null ? expressionHelp : `${lead} ${reading}.`}
      </p>
    </>
  );
}

function FilledTime({
  texts,
  text,
  Field,
  issue,
  onType,
}: Readonly<TimeInputProps>) {
  return (
    <>
      <Field text={text} onType={onType} />
      {issue === undefined ? null : (
        <div
          className={
            issue.severity === 'error'
              ? 'invalid-feedback d-block mb-2'
              : 'form-text mb-2'
          }
        >
          {issue.message}
        </div>
      )}
      <p className="form-text mb-2">{texts.fieldsHelp}</p>
    </>
  );
}

export interface TimeEditorProps extends TimeInputProps {
  /** Os campos dizem o tempo inteiro, sem perda. */
  readonly fits: boolean;
  /** Volta ao tempo com que os campos começam, quando a expressão não cabe neles. */
  readonly onRestart: () => void;
}

/**
 * O tempo em campos ou por escrito.
 *
 * NOTE: a escolha de escrever fica só na tela. O documento guarda um texto só, e os campos reaparecem quando ele cabe
 * neles.
 */
export function TimeEditor({
  fits,
  onRestart,
  ...input
}: Readonly<TimeEditorProps>) {
  const writtenId = useId();
  const [writing, setWriting] = useState(false);
  const written = writing || !fits;
  const TimeInput = written ? WrittenTime : FilledTime;

  function toggle(checked: boolean) {
    setWriting(checked);
    if (!checked && !fits) {
      onRestart();
    }
  }

  return (
    <>
      <TimeInput
        {...input}
        onType={(text) => {
          setWriting(written);
          input.onType(text);
        }}
      />
      <CheckField
        id={writtenId}
        label="Escrever uma expressão"
        checked={written}
        onChange={toggle}
      />
    </>
  );
}
