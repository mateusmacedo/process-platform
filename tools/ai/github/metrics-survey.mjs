import { average, inWindow, round, toTime } from './metrics-time.mjs';

export const SURVEY_TITLE = 'Pesquisa de experiência';

/**
 * Os títulos de seção do formulário `.github/ISSUE_TEMPLATE/4-pesquisa-experiencia.yml`:
 * o GitHub grava cada resposta no corpo da issue sob `### <label>`, e o início
 * do label é o que identifica a pergunta.
 */
export const SURVEY_FIELDS = [
  { key: 'satisfaction', heading: 'Satisfação' },
  { key: 'cognitiveLoad', heading: 'Carga cognitiva' },
  { key: 'flow', heading: 'Fluxo' },
];
export const SURVEY_COMMENT_HEADING = 'Comentário';

const NO_RESPONSE = '_No response_';
const RATING = /^([1-5])\b/;
const HEADING_MARK = '### ';
const UNSAFE_MARKDOWN = /[<>@`|[\]*_#\\]/g;
const COMMENT_LIMIT = 200;
const COMMENTS_SHOWN = 5;

function sectionsOf(body) {
  const sections = [];
  for (const line of body.split('\n')) {
    if (line.startsWith(HEADING_MARK)) {
      sections.push({
        heading: line.slice(HEADING_MARK.length).trim(),
        lines: [],
      });
    } else {
      sections.at(-1)?.lines.push(line);
    }
  }
  return sections.map(({ heading, lines }) => ({
    heading,
    text: lines.join('\n').trim(),
  }));
}

/**
 * Texto de uma resposta livre em uma linha, sem marcação que o Markdown da
 * issue fixada interprete (menção, HTML, link, tabela) e com tamanho limitado.
 */
export function plainText(text, limit = COMMENT_LIMIT) {
  const flat = text.replace(UNSAFE_MARKDOWN, '').replace(/\s+/g, ' ').trim();
  return flat.length > limit ? `${flat.slice(0, limit - 1)}…` : flat;
}

/**
 * Lê o corpo de uma issue do formulário de pesquisa; devolve `null` quando o
 * corpo não traz nenhuma das três notas.
 */
export function parseSurvey(body) {
  const sections = sectionsOf(body ?? '');
  const textOf = (heading) =>
    sections.find((section) => section.heading.startsWith(heading))?.text ?? '';
  const response = {};
  for (const { key, heading } of SURVEY_FIELDS) {
    const match = RATING.exec(textOf(heading));
    response[key] = match ? Number(match[1]) : null;
  }
  if (SURVEY_FIELDS.every(({ key }) => response[key] === null)) return null;
  const comment = textOf(SURVEY_COMMENT_HEADING);
  response.comment = comment === NO_RESPONSE ? '' : plainText(comment);
  return response;
}

/**
 * @param {{createdAt: string, satisfaction: number | null, cognitiveLoad: number | null, flow: number | null, comment: string}[]} responses
 */
export function summarizeSurvey(responses, weeks) {
  const inside = responses.filter((response) =>
    inWindow(weeks, response.createdAt),
  );
  const averages = {};
  for (const { key } of SURVEY_FIELDS) {
    const values = inside
      .map((response) => response[key])
      .filter((value) => value !== null);
    averages[key] = round(average(values));
  }
  const comments = inside
    .filter((response) => response.comment)
    .toSorted((a, b) => toTime(b.createdAt) - toTime(a.createdAt))
    .slice(0, COMMENTS_SHOWN)
    .map((response) => response.comment);
  return { count: inside.length, averages, comments };
}
