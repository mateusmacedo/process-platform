# Fornecedor de inferência da operação assistida

Como ligar, conferir, trocar a chave e desligar a OpenAI e a Anthropic no `assistance-consumer` ([ADR 0065](../adr/0065-operacao-assistida-e-porta-de-inferencia.md)). Vale para o stage `local`, no Floci: ainda não existe conta AWS. O padrão é `deterministic`, que não chama fornecedor e responde com roteiros de teste.

> **Antes de ligar**: nenhuma chamada paga foi feita até 31/12/2026. Leia [O que ainda não foi provado](#o-que-ainda-não-foi-provado).

## O que precisa estar no ar

- O Floci, com os envs `platform` e `data` do Terraform aplicados. O `data` cria os dois segredos **vazios** e publica os ARNs no SSM.
- O `access`, o `assistance` e o `assistance-consumer` implantados, na [ordem de implantação](./ordem-de-implantacao.md).

Nos comandos abaixo, o terminal aponta para o Floci:

```bash
export AWS_ENDPOINT_URL=http://localhost:4566 AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_REGION=us-east-1
```

## Ligar

A ordem é: chave, configuração, implantação e, por último, a chave do espaço no painel.

### 1. Gravar a chave

Quem grava é quem tem a chave, à mão. Ela não vai para chat, arquivo, log, histórico nem argumento de comando.

Num terminal próprio, rode um comando por fornecedor. O roteiro pede a chave e não a mostra na tela:

```bash
bash apps/backend/assistance/scripts/store-provider-key.sh openai
```

```bash
bash apps/backend/assistance/scripts/store-provider-key.sh anthropic
```

Cole a chave quando ele pedir, e nunca na linha do comando. Ele só grava no Floci da própria máquina, recusa entrada que não seja um terminal e recusa texto que não começa como a chave daquele fornecedor. Rodar de novo troca a chave.

Para conferir que há uma versão gravada, sem ler o valor, use o `describe-secret` e procure `VersionIdsToStages`:

```bash
aws secretsmanager describe-secret --secret-id process-platform/local/assistance/openai-api-key
```

O Floci não valida credenciais e atende em `localhost:4566`: quem usa a máquina alcança o segredo. Use uma chave própria para este ambiente, com limite de gasto no console do fornecedor, e revogue-a quando a prova acabar. O `reset` do Floci apaga os volumes, e a chave e os parâmetros têm de ser gravados de novo.

### 2. Gravar modelos, preços e modo

Os parâmetros ficam em `/process-platform/local/us-east-1/assistance-consumer/config/`. Ninguém os cria: sem eles, vale o padrão do `serverless.yml`.

| Parâmetro                  | Valor                                   |
| -------------------------- | --------------------------------------- |
| `inference`                | `deterministic` (padrão) ou `providers` |
| `openai-model`             | Nome do modelo na API                   |
| `openai-price-input`       | Preço da entrada, 1 ou mais             |
| `openai-price-cache-write` | Preço da escrita de cache, 0 ou mais    |
| `openai-price-cache-read`  | Preço da leitura de cache, 0 ou mais    |
| `openai-price-output`      | Preço da saída, 1 ou mais               |
| `anthropic-*`              | Os mesmos cinco, para a Anthropic       |

- O preço é em **milionésimos de dólar por milhão de tokens**, em número inteiro: US$ 2 por milhão é `2000000`.
- Com `providers`, os **dois** fornecedores precisam de modelo e dos quatro preços, mesmo que só um tenha chave. Faltando um, a função das sugestões não parte.
- O preço vem daqui, e não do fornecedor: o gasto registrado e o teto do mês só valem se ele estiver certo. Na OpenAI, o código cobra o dobro na entrada e 1,5 vez na saída quando o pedido passa de 272 mil tokens de entrada.

Os valores do exemplo foram lidos na documentação dos fornecedores em 30/12/2026 e não foram conferidos em fatura. Confira a página de preços antes de gravar; a escolha do modelo é sua.

```bash
definir() {
  aws ssm put-parameter --type String --overwrite \
    --name "/process-platform/local/us-east-1/assistance-consumer/config/$1" --value "$2"
}
definir openai-model gpt-6.2-sol
definir openai-price-input 2000000
definir openai-price-cache-write 2500000
definir openai-price-cache-read 100000
definir openai-price-output 10000000
definir anthropic-model claude-sonnet-5-6
definir anthropic-price-input 2000000
definir anthropic-price-cache-write 2500000
definir anthropic-price-cache-read 100000
definir anthropic-price-output 10000000
definir inference providers
```

### 3. Implantar

O SSM é lido na publicação: mudar um parâmetro só vale depois de implantar. Quando o modo muda, publique também a API, que usa o modo para dizer se a resposta é de teste.

```bash
pnpm nx deploy assistance-consumer
```

```bash
pnpm nx deploy assistance
```

### 4. Ligar no espaço

No painel, em Administração, na tela do espaço, no cartão **Operação assistida**: ligue a chave e escolha o fornecedor. Quem altera precisa de `workspace:manage`. O teto de gasto é de US$ 10 por espaço e por mês (`processplatform.assistance.monthly-limit-micros`).

## Conferir que ligou

Peça uma sugestão pelo editor de processo e procure estas linhas do `assistance-consumer`. Com a [pilha de observabilidade](./observabilidade-local.md), no Loki:

```logql
{service_name="assistance-consumer"} |= `Inference mode=`
{service_name="assistance-consumer"} |= `Suggestion answered`
```

Sem a pilha:

```bash
aws logs tail /aws/lambda/assistance-consumer-local-suggestions --since 15m
```

| O que procurar                                                   | O que prova                                              |
| ---------------------------------------------------------------- | -------------------------------------------------------- |
| `Inference mode=providers openaiModel=… anthropicModel=…`        | A função das sugestões partiu com os fornecedores        |
| `Suggestion answered … provider=… model=…`, com o nome do modelo | A resposta veio do fornecedor; no teste, `deterministic` |
| `ProviderCostMicros` acima de zero                               | Houve consumo, pela tabela de preços configurada         |

- A linha da partida sai na primeira invocação depois da implantação.
- A função `inbox` registra `Inference mode=deterministic` sempre, porque não chama modelo e não recebe a configuração. Olhe a da função `suggestions`.
- `ProviderTurns` sai também no modo de teste: sozinha, não prova fornecedor real.
- O painel deixa de mostrar "Resposta de teste" quando a API lê o modo `providers`. Ela o lê na publicação, do mesmo parâmetro.

Se a configuração estiver errada, a partida falha com uma mensagem que cita a propriedade (`… é obrigatória`, `… precisa ser um preço em micros por milhão de tokens` ou `inference aceita deterministic ou providers`). As mensagens voltam à fila e, depois de 5 entregas, vão para a DLQ ([runbook](../runbooks/dlq-da-operacao-assistida.md)).

### Medidas e alertas

No painel **Operação assistida** do Grafana:

| Medida                                     | Gráfico                                 |
| ------------------------------------------ | --------------------------------------- |
| `ProviderTurns`, por `Provider` e `Status` | Voltas por fornecedor e estado          |
| `ProviderTurnMillis`                       | Tempo da volta por fornecedor           |
| `ProviderTokens`, por `Provider` e `Kind`  | Tokens por tipo                         |
| `ProviderCostMicros`                       | Custo por fornecedor                    |
| `ProviderCircuitOpen`                      | Voltas recusadas com o disjuntor aberto |

Os alertas são **Fornecedor da operação assistida indisponível**, que dispara com volta recusada pelo disjuntor, e **Fornecedor da operação assistida sem configuração**, com volta `MISCONFIGURED`. Cada volta tem também o span `assistance turn`, com o fornecedor, o modelo, os tokens e o estado.

## O que cada estado da volta quer dizer

Uma volta é uma chamada ao fornecedor. Uma sugestão tem até 2 tentativas, com 1 segundo de pausa, e cada volta tem 45 segundos.

| Estado          | Quando                                                           | A sugestão termina ou repete          | O que fazer                                                                  |
| --------------- | ---------------------------------------------------------------- | ------------------------------------- | ---------------------------------------------------------------------------- |
| `COMPLETED`     | O modelo respondeu                                               | Segue                                 | Nada                                                                         |
| `REFUSED`       | O modelo recusou                                                 | Falha: `model_refused`                | Ver o que a pessoa pediu; repetir o mesmo texto tende a dar o mesmo          |
| `TRUNCATED`     | A resposta foi cortada (limite de 4 mil tokens ou janela cheia)  | Falha: `answer_too_long`              | Pedir menos de cada vez; se for frequente, rever o limite no código          |
| `OUT_OF_SHAPE`  | A resposta não segue o contrato                                  | Repete; depois `out_of_contract`      | Se for frequente, abrir issue com o modelo e o horário                       |
| `LIMITED`       | HTTP 429                                                         | Repete; depois `provider_limited`     | Esperar; conferir o limite da conta no fornecedor                            |
| `UNAVAILABLE`   | HTTP 5xx ou 408, conexão recusada, nome sem resolução, disjuntor | Repete; depois `provider_unavailable` | Ver o estado do fornecedor e a saída de rede                                 |
| `MISCONFIGURED` | Segredo ausente, vazio ou ilegível; outro HTTP 3xx ou 4xx        | Falha na hora: `provider_error`       | Ver o `httpStatus` no log: 401 ou 403 é chave; 400 ou 404 é modelo ou pedido |
| `UNFINISHED`    | A volta acabou sem fim: prazo, queda no meio do fluxo ou sem uso | Repete; depois `provider_unavailable` | O gasto fica contado pelo máximo (`SpendHeldAtMaximum`)                      |

`UNFINISHED` aparece só na medida e no span. As linhas de log, sem o texto de ninguém:

- `Provider failed provider=… status=… httpStatus=… cause=…`
- `Provider key unavailable provider=… cause=…` (`ERROR`)
- `Turn not completed suggestionId=… provider=… status=… cause=…`
- `Provider circuit opened provider=…` e `Provider circuit closed provider=…`

Um HTTP 400 "Schema is too complex" da Anthropic não tem chave de configuração que o contorne: volte ao modo de teste ou desligue o espaço, e abra uma issue.

## O disjuntor

Cada fornecedor tem o seu, para um fornecedor fora do ar não segurar as sugestões até o prazo.

- Abre depois de **3 falhas seguidas**. Aberto, responde `UNAVAILABLE` sem chamar, por **30 segundos**, e então deixa passar uma tentativa: se der certo, fecha; se falhar, abre de novo.
- Contam como falha: `LIMITED`, `UNAVAILABLE`, volta sem fim e a volta cortada no prazo.
- Não contam: `MISCONFIGURED`, `REFUSED`, `TRUNCATED` e `OUT_OF_SHAPE`. O cancelamento da pessoa entra como sucesso.
- O estado fica na memória de cada instância da função (até 5): uma pode estar aberta e outra não, e uma instância nova começa fechada. Não há como fechá-lo à mão.

## Trocar a chave

1. Crie a chave nova no fornecedor, sem revogar a antiga.
2. Grave-a como no passo 1. Não é preciso implantar.
3. Espere 5 minutos: cada instância guarda a chave por esse tempo. Um 401 ou 403 faz a chave ser relida na volta seguinte.
4. Revogue a antiga.

## Desligar

| Objetivo                                     | Como                                                            | Efeito                                                                   |
| -------------------------------------------- | --------------------------------------------------------------- | ------------------------------------------------------------------------ |
| Parar um espaço, na hora                     | No cartão **Operação assistida**, desligue a chave do espaço    | Recusa pedido novo e é conferida antes de cada chamada; sem implantação  |
| Parar as chamadas pagas de todos, em minutos | `inference` em `deterministic` e implantar os dois serviços     | Nada vai ao fornecedor; quem tem a chave ligada recebe resposta de teste |
| Chave vazada                                 | Revogue no console do fornecedor, antes de qualquer outra coisa | As voltas saem `MISCONFIGURED`                                           |

Para voltar ao modo de teste:

```bash
aws ssm put-parameter --type String --overwrite \
  --name /process-platform/local/us-east-1/assistance-consumer/config/inference --value deterministic
```

```bash
pnpm nx deploy assistance-consumer
```

```bash
pnpm nx deploy assistance
```

`deterministic` não desliga o recurso: as pessoas continuam pedindo e recebem os roteiros. Para o recurso sumir para elas, desligue a chave de cada espaço.

## O que não é guardado nem registrado

- A chave não vai para log, exceção, `toString`, tabela nem fila. Fica em memória, na instância da função.
- Texto da pessoa, resposta do modelo e argumento ou resultado de ferramenta não vão para log, medida nem trace. Da falha saem só o tipo dela e o estado HTTP: o corpo do erro do fornecedor não é registrado (`dev.langchain4j` fica em `OFF`).
- O raciocínio do modelo passa de uma volta para a outra só em memória.
- Na tabela, o texto, as respostas e o contexto saem no desfecho. As partes gravadas guardam o trecho do texto em que se apoiam, apagado no cancelamento, na perda de permissão ou na exclusão do espaço com o pedido aberto, e nos demais casos pela validade da tabela.

### O que fica com o fornecedor

Lido na documentação em 30/12/2026, **não reconferido**. Confira antes de mandar dado de verdade.

| Fornecedor | Treino                                                                                                     | Retenção                                                                                                                                                             |
| ---------- | ---------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| OpenAI     | Não treina com dado da API, salvo adesão (guia "your data")                                                | Registros de monitoramento até 30 dias; o pedido vai com `store: false`; cache de prompt de pelo menos 30 minutos; retenção zero só com aprovação                    |
| Anthropic  | "Anthropic may not train models on Customer Content from Services" (Commercial Terms, vigência 17/06/2025) | O artigo 7996866 de `privacy.claude.com` diz que entradas e saídas são apagadas em até 30 dias, e que violação de uso fica até 2 anos                                |
| Anthropic  |                                                                                                            | A página `api-and-data-retention` diz que o conteúdo não é retido por padrão. As duas fontes não foram conciliadas. O esquema das ferramentas fica em cache até 24 h |

Vale a retenção padrão de cada um só para a prova, com **dado sintético**. A retenção do piloto com dado de verdade é escolha do mantenedor, porque envolve contrato ([#282](https://github.com/mateusmacedo/process-platform/issues/282)).

## Avaliar os modelos

A avaliação roda casos sintéticos nos dois modelos e mede quantos cada um acerta, o tempo (p50 e p95), os tokens e o custo. Ela **gasta dinheiro**: fica fora do `test`, do `check` e do CI, e só roda por pedido. Os casos estão em `apps/backend/assistance/consumer/src/test/resources/evaluation/cases`, e o `EvaluationCasesTest` os confere no determinístico, sem custo.

Ela pede três coisas:

- o Floci no ar com as chaves gravadas (passo 1 de "Ligar"). O programa lê a chave do Secrets Manager local, pela mesma classe da aplicação, e recusa um endereço fora desta máquina. Modelos, preços e nomes dos segredos vêm de `evaluation/models.properties`, nos recursos de teste, com os valores deste guia, e uma variável de ambiente troca qualquer um;
- o livro-caixa, `apps/backend/assistance/consumer/evaluation/spend.json`. Ele é versionado e soma o gasto de todas as rodadas do projeto: nunca o recrie nem o zere, rode a avaliação de uma cópia do repositório só, e faça o commit dele logo depois de cada rodada. Sem o arquivo, ilegível ou em uso por outra rodada, nada é enviado;
- `ASSISTANCE_EVALUATION=paid`.

A primeira chamada é de um caso só, num modelo só:

```bash
ASSISTANCE_EVALUATION=paid \
ASSISTANCE_EVALUATION_CASES=B-01 \
ASSISTANCE_EVALUATION_MODELS=claude-sonnet-5-6 \
./gradlew --no-daemon :assistance-consumer:evaluateModels
```

| Variável                            | Sem ela                                                                                                 |
| ----------------------------------- | ------------------------------------------------------------------------------------------------------- |
| `ASSISTANCE_EVALUATION_CASES`       | todos os casos; aceita nomes separados por vírgula, e o nome de um caso com rodadas (`D-01`) leva todas |
| `ASSISTANCE_EVALUATION_MODELS`      | os dois modelos; aceita nomes separados por vírgula                                                     |
| `ASSISTANCE_EVALUATION_REPETITIONS` | uma repetição; vai de 1 a 3                                                                             |
| `AWS_ENDPOINT_URL`                  | `http://localhost:4566`                                                                                 |

Rode primeiro uma repetição de todos os casos, leia o total do livro-caixa e só então as repetições seguintes.

O teto é de US$ 20,00, somado entre as rodadas. Antes de cada volta o programa grava no livro-caixa o custo máximo dela e só então a envia; a volta que passaria do teto não é enviada, e a que termina sem informar o custo continua valendo o máximo.

A saída é uma tabela por modelo e o motivo de cada caso reprovado, sem o texto gerado. As respostas, com o texto, ficam em `apps/backend/assistance/consumer/build/evaluation/`, que o git ignora. Caso reprovado não falha a tarefa. Ela falha quando a rodada de um modelo é interrompida: o livro-caixa recusou uma volta, ou uma volta terminou sem custo informado (fornecedor fora do ar, em limite, com a configuração errada ou com resposta quebrada). O modelo para nessa volta, para o teto não acabar em reservas, e o caso interrompido não conta como reprovado. Resolvida a causa, rode de novo só os casos que faltam.

## Entrar com um fornecedor novo

O fornecedor novo é um adaptador novo sobre a mesma porta, escrito uma vez na lib. O núcleo do `assistance` não muda: ele só conhece a porta `TurnInference`. Escolher outro fornecedor é decisão do mantenedor e atualiza o [ADR 0065](../adr/0065-operacao-assistida-e-porta-de-inferencia.md).

1. **O valor.** Acrescente o fornecedor em `InferenceProvider`, na lib [`inference`](../../packages/inference/README.md).
2. **O adaptador.** Em [`inference-langchain4j`](../../packages/inference-langchain4j/README.md), acrescente ao `build.gradle` o módulo do LangChain4j daquele fornecedor, na versão dos outros, e regenere os locks e os checksums. Escreva o adaptador sobre `LangChain4jTurnInference`, como `OpenAiTurnInference` e `AnthropicTurnInference`, e a fábrica dele em `ProviderSettings`. Ele trata o que é só do fornecedor: esquema aceito, recusa, resposta cortada, contagem de tokens e erros. Nenhum adaptador chama a API nem o SDK do fornecedor direto.
3. **A suíte de contrato.** Crie o teste que estende `HttpTurnInferenceContract`, a mesma suíte dos outros, contra o servidor falso. O adaptador só entra com ela inteira verde.
4. **A chave.** Acrescente o segredo vazio no env Terraform `infra/terraform/envs/local/data` e o fornecedor no `store-provider-key.sh`. Quem tem a chave a grava, como em [Gravar a chave](#1-gravar-a-chave).
5. **A configuração.** No `assistance-consumer`, acrescente modelo, preços e o ARN do segredo no `serverless.yml` e no `application.properties`, com a permissão de leitura só daquele segredo, e monte o adaptador em `UseCases`.
6. **A tela.** Acrescente o fornecedor no contrato `assistance-contract.ts` e nas opções do cartão da operação assistida, com o teste de unidade e o e2e.
7. **A avaliação.** Acrescente os modelos em `models.properties` e rode os mesmos casos, como em [Avaliar os modelos](#avaliar-os-modelos). A rodada é paga e precisa do teto aprovado.
8. **Os dados.** Registre em [O que fica com o fornecedor](#o-que-fica-com-o-fornecedor) o que ele retém, por quanto tempo e se usa os dados para treino, com a fonte oficial.

O espaço continua no fornecedor que escolheu: nada passa para o novo sem a troca no cartão.

## O que ainda não foi provado

- **Nenhuma chamada paga foi feita.** Os pedidos e as respostas dos adaptadores foram escritos a partir da documentação dos fornecedores e testados contra um servidor falso. Formato do fluxo, recusa, raciocínio entre voltas, esquema aceito, preços e tempo de geração só se confirmam com chave real.
- **Build nativo**: não conferido com o `langchain4j` 1.26.0, que pede um Jackson mais novo que o do Quarkus. O stage `local` usa o build JVM.
- **Saída de rede**: não conferido que a Lambda no Floci alcança `api.openai.com` e `api.anthropic.com`. Uma chave falsa que volta `MISCONFIGURED` com `httpStatus=401` prova o caminho sem gastar.
- Os comandos deste guia não foram executados.
