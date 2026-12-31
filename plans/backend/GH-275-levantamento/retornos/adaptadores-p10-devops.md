# P10 devops: segredos, configuração e sinais dos fornecedores (#277)

Sem commit, apply, deploy, Floci, gradle, `nx` nem build. Sem subagente.

## Arquivos alterados

| Arquivo                                                                                | Mudança                                                                                                  |
| -------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------- |
| `apps/backend/assistance/consumer/serverless.yml`                                      | 13 variáveis e a permissão dos dois segredos, só na função `suggestions`; `NOTE` do `provider` corrigido |
| `infra/terraform/modules/observability-stack/config/grafana-dashboard-assistance.json` | gráficos 15 a 19                                                                                         |
| `infra/terraform/modules/observability-stack/config/grafana-alerts.yaml`               | 2 alertas                                                                                                |
| `infra/terraform/modules/observability-stack/tests/observability_stack.tftest.hcl`     | medidas, expressões dos gráficos, alertas e lista de `uid`                                               |
| `infra/terraform/modules/observability-stack/README.md`                                | alertas novos                                                                                            |

O diff desses arquivos já trazia mudanças sem commit de passos anteriores (gráfico 14 e a asserção de `SuggestionResolutions`), que não mexi.

`infra/terraform/envs/local/data/**` não mudou: os segredos e os parâmetros `assistance/{openai,anthropic}-key/secret-arn` já existem (`main.tf:58-61`, `429-433`, `563-564`). O Collector não mudou: ele lê `span-attributes.json` (`main.tf:45`, `scripts/render-collector-config.sh:10`).

## Verificação

- Linha de base: `terraform test` do `observability-stack` com 31 passando.
- Vermelho, antes do código: 1 `run` falhando, com "Falta uma medida no painel do domínio dela.", "O painel da operação assistida mostra voltas, tempo, tokens por tipo, custo e recusas do disjuntor por fornecedor." e "Faltam os alertas de fornecedor indisponível e sem configuração, por fornecedor, em 5 minutos."
- Depois dos gráficos e alertas: falhou a lista exata de `uid` dos alertas; acrescentei os dois.
- Final: `terraform test` 31 passando, 0 falhas; `terraform fmt -check` e `validate` sem erro; Biome sem erro nos 3 arquivos YAML e JSON; o `serverless.yml` é YAML válido (`suggestions`: 14 variáveis contando o handler, 2 declarações de `GetSecretValue`; `inbox`: 1 e 1).

## Comandos negados

1. Um comando único (edição do teste por `python3` em heredoc, `terraform fmt -recursive` e `terraform test`) foi negado com "Permissão negada sem perguntar". Não repeti o comando. Conferi que nada foi gravado, fiz as edições pela ferramenta `Edit` e rodei o `terraform test` à parte. O `fmt` rodou depois só com `-check`.
2. O Biome direto foi negado pelo gancho `heavy-guard`; rodei pelo `heavy-run`, como a mensagem manda.

## Sinais e onde aparecem

Painel "Operação assistida" (Grafana local), lendo as linhas EMF do `assistance-consumer`:

| Sinal                                               | Onde                                                      |
| --------------------------------------------------- | --------------------------------------------------------- |
| `ProviderTurns` por `Provider` e `Status`           | gráfico 15                                                |
| `ProviderTurnMillis`, p50 e p95                     | gráfico 16                                                |
| `ProviderTokens` por `Provider` e `Kind`, sem total | gráfico 17                                                |
| `ProviderCostMicros`                                | gráfico 18                                                |
| `ProviderCircuitOpen`                               | gráfico 19 e alerta `assistencia-fornecedor-indisponivel` |
| `ProviderTurns` com `Status` `MISCONFIGURED`        | alerta `assistencia-fornecedor-sem-configuracao`          |

## Decisões

| Questão                             | Opções                                                                                                                                                                                                            | Escolhida e porquê                                                                                                                                                                                                 |
| ----------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| O que `ProviderCircuitOpen` mostra  | "aberturas do disjuntor", como diz o pedido; **voltas recusadas com o disjuntor aberto**                                                                                                                          | o teste `CircuitBreakingTurnInferenceTest` (linhas 41 a 57) dá 2 linhas para 2 chamadas recusadas: a medida conta recusas. Titular "aberturas" mentiria. As aberturas ficam no `WARN`, cujo texto ainda não existe |
| Janela do alerta de `MISCONFIGURED` | 10 min; **5 min**                                                                                                                                                                                                 | o pedido não diz; igual ao alerta vizinho dele. Sem `for`                                                                                                                                                          |
| Condição dos alertas                | agrupar tudo; **`sum by (fornecedor)` > 0**                                                                                                                                                                       | o pedido pede por fornecedor                                                                                                                                                                                       |
| Nomes no SSM                        | um JSON; **um parâmetro por valor** em `assistance-consumer/config/{inference,openai-model,openai-price-input,openai-price-cache-write,openai-price-cache-read,openai-price-output}` e o mesmo para `anthropic-*` | segue o `config/log-level` e as propriedades do P8                                                                                                                                                                 |
| Onde fica a permissão               | juntar à declaração do client de máquina; **declaração própria com os dois ARNs**                                                                                                                                 | deixa o `inbox` igual e separa os motivos                                                                                                                                                                          |
| Texto do alerta                     | com `{{ $labels }}`; **sem variável**                                                                                                                                                                             | o Grafana interpola `$` no provisionamento, e os alertas vizinhos não usam                                                                                                                                         |
| `LIMITED` sustentado (desenho §6)   | criar o alerta; **não criar**                                                                                                                                                                                     | o pedido lista dois                                                                                                                                                                                                |

## Pendências para quem orquestra

- **Backend (P9), antes de publicar:** no modo `deterministic`, a aplicação precisa partir com os modelos e preços **vazios** (`suggestions`) e **ausentes** (`inbox`), e sem os ARNs no `inbox`. O MicroProfile trata valor vazio como ausente: as propriedades precisam ser `Optional` ou ter padrão, com validação só em `providers`. Não conferido: no momento deste retorno, o `application.properties` ainda não tinha essas propriedades.
- **Backend (P9):** `gen_ai.*` e `turn.status` ainda não estão em `span-attributes.json`.
- O alerta de indisponibilidade só dispara se houver volta recusada: disjuntor aberto sem tráfego não alerta.
- Os parâmetros `assistance-consumer/config/*` não são criados por ninguém: valem os padrões. Para o modo `providers` é preciso gravá-los no SSM e publicar de novo (o `serverless` resolve na publicação). Nenhum guia descreve isso ainda.
- Fora do meu escopo e não editados: `apps/backend/assistance/README.md` (quadro de sinais, exigido pelo `AGENTS.md` do serviço) e `docs/guides/observabilidade-de-recurso-novo.md`.

## Não conferido

Publicação, IAM e variáveis na função; gráficos e alertas num Grafana no ar; as linhas EMF reais (o código do P9 ainda não existia, e os nomes vêm dos testes do P8).
