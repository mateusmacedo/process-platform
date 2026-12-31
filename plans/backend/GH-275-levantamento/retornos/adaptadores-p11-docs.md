# P11: guia do fornecedor de inferência (#277, arquiteto)

Data: 30/12/2026. Só documentos. Sem commit, Gradle, `nx`, apply, deploy, build, subagente nem comando de segredo.

## Arquivos alterados

| Arquivo                                                     | Mudança                                                                                           |
| ----------------------------------------------------------- | ------------------------------------------------------------------------------------------------- |
| `docs/guides/fornecedor-de-inferencia.md`                   | novo                                                                                              |
| `docs/README.md`                                            | uma linha, para o guia                                                                            |
| `docs/adr/0065-operacao-assistida-e-porta-de-inferencia.md` | subitens em "Um adaptador por fornecedor": biblioteca, disjuntor, falhas, retenção e link do guia |
| `apps/backend/assistance/README.md`                         | seção "Fornecedores do modelo", com os sinais do consumidor e o aviso de teste fixo               |

O ADR e o README já tinham mudanças sem commit de passos anteriores, que não mexi.

## Verificação

`check-instructions.mjs`, `check-floci-only.mjs` e `check-legacy-name.mjs`: ok. Biome (`format --write`, pelo `heavy-run`) nos quatro arquivos; ele só reformatou. Os comandos do guia **não** foram executados.

## Achados para quem orquestra

1. **O painel marca "Resposta de teste" também com fornecedor real.** `assistance.test-answers=true` está fixo em `apps/backend/assistance/src/main/resources/application.properties:64-66`, e o `apps/backend/assistance/serverless.yml` não o troca. O próprio comentário diz que o adaptador real desliga o aviso. Sugestão: a API ler o mesmo `assistance-consumer/config/inference` do SSM (ou um parâmetro comum). É do backend e do devops; precisa sair antes de ligar `providers` para pessoas.
2. **Sem chave `strict-tools`.** O desenho (2.2) a previa para o 400 "Schema is too complex"; `ProviderSettings.withStrictTools` existe, e `UseCases.providers` não lê nada que o use.
3. **`consumer/README.md` defasado**, fora da minha lista: diz que os spans não têm atributo, não lista `Provider*` nem o disjuntor, e a estrutura cita só o determinístico em `adapters/out/inference/`.
4. **`docs/guides/observabilidade-de-recurso-novo.md`**, citado pelo P10, não foi conferido nem editado.
5. **Sabotagem vista na leitura**: a primeira leitura de `CircuitBreakingTurnInference` trazia `judge(verdict, true)` no `onTermination`; a releitura traz `reachedDeadline(...)` (linha 110), que é o que o guia descreve. Conferir que o arquivo ficou restaurado.
6. O pedido cita `regras-comuns.md`, que ainda fala da GH-313 e da worktree GH-322; segui a pasta do pedido do team lead.

## Decisões

| Questão                                           | Opções                                                                                                      | Escolhida e porquê                                                                                                                                                                       | Fonte                                                            |
| ------------------------------------------------- | ----------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------- |
| Como gravar a chave sem ela ir à linha de comando | `--secret-string <valor>`; arquivo temporário; **`read -rs` e `file:///dev/stdin`**; interface web do Floci | o valor não entra em argumento, histórico nem arquivo, e o `printf '%s'` não põe quebra de linha. A leitura por `file:///dev/stdin` não foi executada; a interface web não foi conferida | pedido P11; `SecretsManagerProviderKeys` (o valor não é aparado) |
| Como descrever o "desligar"                       | só o modo `deterministic`, como o pedido; **modo, chave do espaço e revogação**                             | `deterministic` para o gasto, mas as pessoas continuam recebendo roteiros; a chave do espaço corta na hora, sem implantar                                                                | `UseCases.inferenceFor`; ADR 0065                                |
| Modelos e preços no exemplo                       | marcadores vazios; **os valores do desenho, datados e marcados como não conferidos**                        | sem a unidade em número o operador erra por um fator de um milhão                                                                                                                        | desenho 1.2 e 2.4                                                |
| Versão da biblioteca no ADR                       | registrar só a 1.26.0; **1.26.0 com a condição e o plano B**                                                | o relatório, na questão 1, condiciona à suíte de contrato e ao build nativo, ainda não provados                                                                                          | `GH-275-relatorio-de-decisoes.md`                                |
| Sinais no README da API                           | não mexer; **seção curta com link para o guia**                                                             | o `AGENTS.md` do serviço pede o sinal novo no quadro do README, e o P10 apontou a falta                                                                                                  | `apps/backend/assistance/AGENTS.md`; retorno P10                 |
| Estados HTTP                                      | os do desenho (400 a 404); **os do código**                                                                 | `ProviderFailures.ofHttp`: 429, depois 5xx e 408, e o resto de 3xx e 4xx é `MISCONFIGURED`                                                                                               | `packages/inference-langchain4j`                                 |

## Não conferido

Nada foi executado no Floci: os comandos, o nome do grupo de log (inferido da convenção do Serverless e do padrão do Collector), o `service_name` no Loki e o caminho no menu do painel. A retenção e os preços dos fornecedores vêm do desenho e não foram relidos na fonte.

## Depende de outro papel

Os achados 1 e 2 (backend e devops) e o 3 (documentação do consumidor).
