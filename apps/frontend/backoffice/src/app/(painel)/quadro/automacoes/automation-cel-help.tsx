const CEL_VARIABLES: readonly {
  readonly name: string;
  readonly help: string;
}[] = [
  { name: 'entrada.evento.tipo', help: 'tipo do fato, como card.moved' },
  { name: 'entrada.evento.versao', help: 'versão do fato, como 1' },
  {
    name: 'entrada.evento.instante',
    help: 'instante agendado, em UTC; só na agenda',
  },
  {
    name: 'entrada.evento.causa',
    help: 'causa do encerramento do processo, como completed; só no processo encerrado',
  },
  { name: 'entrada.cartao.id', help: 'identificador do cartão' },
  { name: 'entrada.cartao.titulo', help: 'título do cartão' },
  { name: 'entrada.cartao.coluna', help: 'coluna atual do cartão' },
  { name: 'entrada.cartao.responsavel', help: 'responsável, ou vazio' },
  { name: 'entrada.cartao.prazo', help: 'prazo, ou vazio' },
  { name: 'entrada.cartao.etiquetas', help: 'lista de etiquetas' },
  {
    name: 'entrada.cartao.campos',
    help: 'campos do tipo do cartão, como texto: número sem zeros à direita e sim ou não como true ou false',
  },
  { name: 'entrada.cartao.pai', help: 'identificador do cartão pai, ou vazio' },
  {
    name: 'entrada.cartao.irmaos.total',
    help: 'irmãos com o próprio cartão, sem arquivados; zero sem pai',
  },
  {
    name: 'entrada.cartao.irmaos.concluidos',
    help: 'irmãos na coluna de conclusão',
  },
];

const CEL_EXAMPLE =
  'entrada.cartao.pai != "" && entrada.cartao.irmaos.total == entrada.cartao.irmaos.concluidos';

/** A lista das variáveis que a condição enxerga, com um exemplo, recolhida para não pesar no formulário. */
export function CelVariablesHelp() {
  return (
    <details className="form-text mt-1">
      <summary>Variáveis da condição</summary>
      <ul className="mt-2 mb-2">
        {CEL_VARIABLES.map((variable) => (
          <li key={variable.name}>
            <code>{variable.name}</code>: {variable.help}
          </li>
        ))}
      </ul>
      <p className="mb-0">
        Exemplo, para o pai que segue os filhos: <code>{CEL_EXAMPLE}</code>
      </p>
    </details>
  );
}
