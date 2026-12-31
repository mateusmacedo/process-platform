import { useEffect, useEffectEvent, useState } from 'react';

import type {
  ValidationIssue,
  ValidationResult,
} from '@/shared/api/process-contract';
import { payloadOfText } from '../document-payload';
import type { ProcessDocument } from '../model/document';
import { serializeDocument } from '../model/draft';
import type { DocumentValidator } from '../use-document-validation';
import { type DataDiagnosis, diagnoseData } from './model/diagnose-data';

export interface DataDiagnosisParams {
  readonly validator?: DocumentValidator;
  readonly document: ProcessDocument;
  readonly levelPath: readonly string[];
}

interface Answer {
  readonly documentText: string;
  readonly result: ValidationResult;
}

/** Os problemas do nível aberto: os de dentro de um subprocesso vêm separados dos do desenho principal. */
function issuesAt(
  { issues, levels }: ValidationResult,
  levelPath: readonly string[],
): readonly ValidationIssue[] {
  if (levelPath.length === 0) {
    return issues;
  }
  const opened = levels.find(
    ({ path }) =>
      path.length === levelPath.length &&
      path.every((step, index) => step === levelPath[index]),
  );
  return opened?.issues ?? [];
}

/** O dado inexistente que a validação aponta no desenho de agora. */
export function useDataDiagnosis({
  validator,
  document,
  levelPath,
}: DataDiagnosisParams): DataDiagnosis | null {
  const documentText = serializeDocument(document);
  const [answer, setAnswer] = useState<Answer | null>(null);

  const validate = useEffectEvent(async (text: string) => {
    const reply = await validator?.(payloadOfText(text) ?? {});
    return reply?.ok ? reply.value : undefined;
  });
  useEffect(() => {
    let current = true;
    void validate(documentText).then((result) => {
      if (current && result !== undefined) {
        setAnswer({ documentText, result });
      }
    });
    return () => {
      current = false;
    };
  }, [documentText]);

  if (answer?.documentText !== documentText) {
    return null;
  }
  return diagnoseData({
    document,
    issues: issuesAt(answer.result, levelPath),
    levelPath,
  });
}
