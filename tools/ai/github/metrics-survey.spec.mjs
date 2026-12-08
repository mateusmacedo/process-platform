import { readFileSync } from 'node:fs';
import path from 'node:path';

import { describe, expect, it } from 'vitest';

import { ROOT } from './gh.mjs';
import {
  parseSurvey,
  plainText,
  SURVEY_COMMENT_HEADING,
  SURVEY_FIELDS,
  SURVEY_TITLE,
  summarizeSurvey,
} from './metrics-survey.mjs';
import { lastWeeks } from './metrics-time.mjs';
import { SURVEY_LABEL } from './tracking.mjs';

const BODY = [
  '### Satisfação com o fluxo de trabalho',
  '',
  '4 - Satisfeito',
  '',
  '### Carga cognitiva',
  '',
  '2 - Baixa',
  '',
  '### Fluxo (foco sem interrupções)',
  '',
  '5 - Sempre',
  '',
  '### Comentário',
  '',
  'Os hooks ajudam @maintainer e `quebram` | às vezes <b>sempre</b>.',
].join('\n');

const TEMPLATE = readFileSync(
  path.join(ROOT, '.github/ISSUE_TEMPLATE/4-pesquisa-experiencia.yml'),
  'utf8',
);

describe('parseSurvey', () => {
  it('lê as três notas e o comentário sem marcação', () => {
    expect(parseSurvey(BODY)).toEqual({
      satisfaction: 4,
      cognitiveLoad: 2,
      flow: 5,
      comment: 'Os hooks ajudam maintainer e quebram às vezes bsempre/b.',
    });
  });

  it('trata o comentário em branco do GitHub como vazio', () => {
    const body = `${BODY.split('### Comentário')[0]}### Comentário\n\n_No response_`;

    expect(parseSurvey(body).comment).toBe('');
  });

  it('devolve null quando o corpo não tem nenhuma nota', () => {
    expect(parseSurvey('### Outro\n\ntexto')).toBeNull();
    expect(parseSurvey(null)).toBeNull();
  });

  it('deixa a nota ausente como null', () => {
    const response = parseSurvey('### Carga cognitiva\n\n3 - Média');

    expect(response.satisfaction).toBeNull();
    expect(response.cognitiveLoad).toBe(3);
  });
});

describe('plainText', () => {
  it('junta as linhas e limita o tamanho com reticências', () => {
    expect(plainText('a\n\n b')).toBe('a b');
    expect(plainText('x'.repeat(30), 10)).toBe(`${'x'.repeat(9)}…`);
  });
});

describe('summarizeSurvey', () => {
  const weeks = lastWeeks(new Date('2026-12-08T12:00:00Z'), 2);
  const answer = (createdAt, scores, comment = '') => ({
    createdAt,
    satisfaction: scores[0],
    cognitiveLoad: scores[1],
    flow: scores[2],
    comment,
  });

  it('calcula a média de cada pergunta e ordena os comentários do mais novo', () => {
    const summary = summarizeSurvey(
      [
        answer('2026-12-01T10:00:00Z', [4, 2, 3], 'primeiro'),
        answer('2026-12-07T10:00:00Z', [5, 4, null], 'segundo'),
        answer('2026-09-01T10:00:00Z', [1, 1, 1], 'fora da janela'),
      ],
      weeks,
    );

    expect(summary).toEqual({
      count: 2,
      averages: { satisfaction: 4.5, cognitiveLoad: 3, flow: 3 },
      comments: ['segundo', 'primeiro'],
    });
  });

  it('devolve médias nulas sem respostas', () => {
    expect(summarizeSurvey([], weeks)).toEqual({
      count: 0,
      averages: { satisfaction: null, cognitiveLoad: null, flow: null },
      comments: [],
    });
  });
});

describe('formulário de pesquisa', () => {
  it('tem as perguntas que o relatório lê, com as mesmas opções de 1 a 5', () => {
    for (const { heading } of [
      ...SURVEY_FIELDS,
      { heading: SURVEY_COMMENT_HEADING },
    ]) {
      expect(TEMPLATE).toMatch(new RegExp(`label: ${heading}`));
    }
    expect(TEMPLATE).toContain(`title: '${SURVEY_TITLE}: '`);
    for (const score of [1, 2, 3, 4, 5]) {
      expect(TEMPLATE).toContain(`- ${score} - `);
    }
  });

  it('abre issue Task só com a label survey, fora do Project e sem milestone', () => {
    expect(TEMPLATE).toContain('type: Task');
    expect(TEMPLATE).toContain(`labels: ['${SURVEY_LABEL}']`);
    expect(TEMPLATE).not.toMatch(/^projects:/m);
    expect(TEMPLATE).not.toMatch(/milestone da entrega|Priority|Estimate/);
  });
});
