import { useEffect, useEffectEvent, useState } from 'react';

import type { ValidationIssue } from '@/shared/api/process-contract';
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
  readonly issues: readonly ValidationIssue[];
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
    return reply?.ok ? reply.value.issues : undefined;
  });
  useEffect(() => {
    let current = true;
    void validate(documentText).then((issues) => {
      if (current && issues !== undefined) {
        setAnswer({ documentText, issues });
      }
    });
    return () => {
      current = false;
    };
  }, [documentText]);

  if (answer?.documentText !== documentText) {
    return null;
  }
  return diagnoseData({ document, issues: answer.issues, levelPath });
}
