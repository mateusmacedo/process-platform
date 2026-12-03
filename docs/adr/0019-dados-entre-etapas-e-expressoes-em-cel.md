# ADR 0019: Dados entre etapas e expressões em CEL

- **Status**: Aceito
- **Data**: 2026-11-28

## Contexto

Até aqui, nenhuma etapa de um processo lia o que outra produziu. Os valores preenchidos ficavam só na trilha da execução, como rótulo e texto, e a trilha tem limite de 300 entradas. A condição de um ramo era um texto livre que ninguém calculava, e toda decisão dependia de uma pessoa. Tarefa automatizada e subprocesso descreviam entradas e saídas em texto.

O objetivo é o de uma ferramenta de fluxo como o Node-RED: o resultado de uma etapa vira entrada das seguintes. No Node-RED isso é feito por uma mensagem única e aberta (`msg`), que cada nó lê e altera. O modelo é simples, mas tem custos conhecidos: os nomes colidem na mesma mensagem, não há contrato entre os nós, e quem cria um objeto novo apaga o que veio antes. Os processos do painel têm etapas humanas, duram dias e precisam de trilha, o que pede um dado com dono e tipo.

A linguagem das expressões precisa rodar no navegador hoje e no backend depois, que no repositório tem serviços em Java e Go ([ADR 0027](./0027-linguagens-do-backend-de-processos.md)). Ela não pode travar a tela nem ler nada além dos dados passados, porque quem escreve a expressão é a pessoa que desenha o processo.

## Decisão

**Cada etapa guarda o que produziu na execução, pelo endereço dela.** `ProcessRun.data` é um mapa do endereço da etapa para os valores dela, fora da trilha. Os valores têm o tipo do campo: número, verdadeiro ou falso, e texto (a data vai como `AAAA-MM-DD`). O campo sem valor fica ausente, nunca nulo. A etapa que roda de novo substitui o que tinha deixado. Caminhos em paralelo não precisam juntar nada, porque cada etapa grava no próprio endereço.

**Etapas e campos têm uma chave estável.** A expressão lê `etapas.<chave do bloco>.<chave do dado>`. A chave é a escrita no editor ou, sem ela, a sugerida pelo nome (sem acento, em minúsculas, com `_`). O roteiro publicado leva a chave já resolvida. Toda etapa que escolhe um caminho oferece `saida`, e a aprovação oferece também `parecer`; por isso um campo não pode usar essas duas chaves.

**As expressões são escritas em CEL (Common Expression Language).** O motor e as telas conhecem só uma porta (`ExpressionEngine`, em `src/shared/process/expression.ts`); o adaptador usa a biblioteca `@bufbuild/cel`. A linguagem não tem laço nem acesso ao ambiente.

Regras do dialeto, que o backend precisa repetir ao reavaliar:

- Só existem os grupos `etapas` e, dentro de um subprocesso, `entrada`.
- Todo número inteiro escrito na expressão é tratado como decimal. Os números dos campos são decimais, e o CEL não mistura inteiro com decimal numa conta: sem essa regra, `valor * 2` falharia.
- Data é texto `AAAA-MM-DD` e compara como texto.

**Onde as expressões entram:**

| Lugar                       | O que a expressão faz                                                                                                  |
| --------------------------- | ---------------------------------------------------------------------------------------------------------------------- |
| Decisão e decisão inclusiva | Com "Decidir sozinho pelas condições" marcado, o motor segue pelo ramo cuja condição for atendida                      |
| Campo de uma etapa          | Calcula o valor com que o campo começa; a pessoa pode alterar                                                          |
| Subprocesso                 | Entradas calculadas com os dados do canvas de fora; saídas calculadas com os de dentro e lidas fora como dado do bloco |

**Quando uma regra não decide, a escolha fica com uma pessoa.** Se nenhuma condição é atendida e não há caminho padrão, ou se uma condição não pode ser calculada, a ficha para na decisão, e o motivo vai para a trilha. Seguir por um caminho qualquer esconderia o erro; travar pararia o processo.

**Tarefa automatizada e envio de mensagem declaram os campos do resultado.** Por enquanto uma pessoa os preenche ao concluir a etapa. O executor de verdade é do backend e vai entregar o resultado pela mesma ação.

Alternativas que ficaram de fora:

- **Mensagem única, como no Node-RED**: colisão de nomes e nenhum contrato entre etapas.
- **JSONata**: é a linguagem do Node-RED, mas permite laço sem fim, teve falhas críticas de execução de código em 2026 e a versão oficial em Go está parada desde 2021.
- **Regras próprias, só por menus**: sem dependência, mas sem cálculo nem montagem de texto, e cada recurso novo seria código nosso em três linguagens.
- **`@marcbachmann/cel-js`**: mesma linguagem, com um terço do tamanho, mas com mais divergências relatadas em relação à especificação. Fica como troca possível, atrás da mesma porta.

## Consequências

- **Ganhos**: decisão automática, valor inicial e subprocesso com entradas e saídas, com a mesma linguagem no navegador e no backend. O editor confere a escrita e aponta o dado que não existe antes de publicar. Os dados da execução aparecem no card e junto do diagrama.
- **Custos e riscos**:
  - A biblioteca soma cerca de 69 KB compactados ao bundle (medido com o esbuild) e ainda está na versão 0.x. Ela fica isolada no adaptador.
  - O navegador não confere tipos antes de calcular: tipo que não combina aparece quando a expressão roda. A conferência de tipos fica para o backend.
  - `has(etapas.x.dado)` devolve falso para valor nulo nessa biblioteca, diferente da especificação. Como campo vazio fica ausente, o caso não ocorre.
  - A paridade com Go e Java não foi testada: ainda não existe backend que avalie expressões. Quando existir, um conjunto de expressões com entrada e resultado esperado precisa rodar nas três linguagens.
  - Renomear um bloco ou campo sem chave escrita muda a chave sugerida. O editor aponta a expressão que ficou sem o dado; escolher o dado no construtor ou copiá-lo de "Dados disponíveis" grava a chave e evita isso.
  - O formato mudou: o roteiro leva as chaves, e a execução leva `data`. Execução e roteiro antigos continuam lidos, sem dados.
- **Gatilho de revisão**: o primeiro backend que avaliar expressões, uma divergência entre as implementações que o dialeto não cubra, ou a necessidade de listas e datas com fuso nas expressões.
