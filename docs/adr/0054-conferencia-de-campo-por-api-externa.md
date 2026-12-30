# ADR 0054: Conferência de um campo do formulário por API externa

- **Status**: Aceito
- **Data**: 2026-12-23

## Contexto

O formulário de uma etapa confere o formato do que a pessoa digita, mas não se o valor existe: um CNPJ bem formado pode não estar no cadastro, e um pedido pode ter sido cancelado. A resposta está numa API de fora, muitas vezes a mesma que as atividades automáticas do processo já chamam por uma conexão do workspace ([ADR 0044](./0044-atividades-automaticas-e-conectores-no-worker-go.md)).

O que já existe não serve como está:

- A atividade `http.request.v1` trata a resposta 4xx como falha, repete por até 5 vezes e guarda o corpo da resposta por 30 dias. Uma conferência pede o contrário: 404 é a resposta, e ela precisa chegar enquanto a pessoa está na tela.
- Só o `activity-worker` lê o segredo da conexão para chamar o destino, com a proteção contra SSRF e o limite de chamadas. Ele é só container e só atende ao Temporal.
- Só os workers falam com o Temporal ([ADR 0040](./0040-topologia-de-mensagens-da-execucao.md)), e a API do `task` é uma Lambda fora da VPC.

## Decisão

**O campo de texto declara a conferência**: `check: { connectionId, path, message, whenUnavailable }`. O caminho tem exatamente um `{valor}`, que ocupa um segmento inteiro ou o valor inteiro de um parâmetro. O método é sempre GET. Até 5 campos por etapa, no primeiro nível do formulário ou como subcampo de um grupo que se repete, e cada subcampo conta como um campo. O campo sem conferência não escreve a propriedade, e o resumo da versão dele não muda.

**O caminho é painel → BFF → `task` → `activity-worker`, e, na resolução de um incidente, painel → BFF → `run` → `activity-worker`.** O módulo do `activity-worker` ganha uma entrada HTTP em Lambda, ao lado do worker do Temporal, com o mesmo núcleo: a leitura do segredo, a proteção contra SSRF, a taxa e as vagas da conexão.

**O destino nunca vai no pedido.** O `task` ou o `run` manda o id da conexão, o caminho, o valor e a pessoa, e o `activity-worker` lê a conexão no `process`, com o próprio cliente de máquina. Se o pedido levasse o destino, quem tivesse o token do `task` mandaria o segredo de qualquer conexão para um servidor próprio.

**A consulta usa POST.** Ela não grava nem dispara efeito de negócio, então continua sendo uma consulta do [ADR 0024](./0024-consulta-entre-servicos-e-operacoes-por-mensagem.md); o verbo muda para o valor, que pode ser um CPF, não ir na URL nem nos logs de acesso.

**O status decide**, e o corpo não é lido:

| Resposta                                                                       | Veredito     |
| ------------------------------------------------------------------------------ | ------------ |
| 2xx                                                                            | aceito       |
| 400, 404, 410 e 422                                                            | recusado     |
| Qualquer outra, prazo esgotado, destino bloqueado, segredo ou conexão ausentes | indisponível |

**O `task` é a autoridade.** Ele confere ao preencher, para avisar cedo, e confere de novo ao decidir, antes de gravar. O veredito nunca vem do navegador, e o agregado recusa a decisão que não traz o veredito de cada campo configurado, inclusive o de cada célula de um grupo. No interpretador, a recusa chegaria depois do `task.decided.v1`, quando o `board`, o `integration` e os webhooks já teriam reagido.

**API fora do ar**: `allow`, o padrão, conclui e grava os campos não conferidos na decisão, no histórico e no evento `task.decided.v1`; o `run` os guarda junto dos valores da etapa, pelo id do campo ou, na célula de um grupo, por `<grupo>/<linha>/<subcampo>`, e junta as marcas das voltas do "para cada" e da tarefa que se repete, e o cartão mostra "Não conferido na API" ao lado do valor. `block` não conclui. Limite de chamadas estourado é `429`, e nunca "indisponível": ninguém passa um valor forçando o limite.

**Limites**: 20 conferências por minuto por pessoa; a conferência ao preencher usa até a metade da taxa e das vagas da conexão, e a da decisão usa o limite inteiro, no mesmo contador das atividades. O resultado fica 5 minutos guardado, e a decisão só o usa quando a API falha. A tabela não guarda o valor: a chave do item é um HMAC do destino, do caminho e do valor.

**Vários valores vão num lote** (`POST .../field-check-batches`), na decisão com grupo e na resolução de um incidente. Cada valor distinto é perguntado uma vez, até 50 por pedido; acima disso, a resposta é `400 too_many_checked_values`. O lote conta 1 no limite da pessoa e 1 por valor distinto chamado na taxa da conexão, e as vagas e a taxa são tomadas antes da primeira chamada: se não couber, o lote inteiro recebe `429`. Uma conexão com taxa por minuto menor que os valores distintos do lote responde sempre `429`: quem opera precisa subir a taxa da conexão.

**Permissões**: confere quem pode concluir a tarefa ou resolver o incidente. O `activity-worker` só atende aos clientes de máquina do `task` e do `run`, com o escopo `connections.check`; o do `run` é próprio da conferência, separado do cliente com que o `run` lê os outros serviços. O `process` aceita o cliente de máquina do `activity-worker`, além do do `run` ([ADR 0033](./0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)).

**A resolução de um incidente também confere.** No `confirm`, o `run` confere os campos preenchidos, inclusive os das células, com a mesma regra do `whenUnavailable`. Um valor recusado, ou sem resposta num campo `block`, barra a resolução com `422 field_check_refused`. Só passa por exceção: a pessoa precisa da permissão `executions:override-check`, além de `executions:manage`, e escreve uma justificativa de 10 a 500 caracteres. A justificativa fica registrada na resolução, e os campos que passaram assim ficam marcados como não conferidos. A exceção existe só na resolução do incidente, e não na tarefa. O papel `Administrador` de um workspace que já existe não ganha a permissão sozinho ([ADR 0049](./0049-migracao-de-execucoes-entre-versoes.md)). Depois do primeiro incidente resolvido com exceção, a versão anterior do `run` não lê aquele registro: a correção é sempre para a frente. A migração, a simulação e a prévia não chamam a API.

**Traces**: a conferência continua o trace de quem chamou (`task` ou `run`) e o repassa ao `process`, com a política do [ADR 0052](./0052-traces-http-com-opentelemetry-nos-servicos.md); a API externa e o provedor de identidade não recebem contexto de trace, e o valor não entra no span.

**Prazos**: 3 s para a API externa e 8 s para a conferência inteira, contados no `task` e no `run`, para a resposta caber nos 10 s do BFF. Quando a partida a frio estoura os 8 s, o resultado é indisponível: ao preencher, a tela avisa e a pessoa segue; ao decidir, vale o `whenUnavailable` do campo. A conferência ao preencher acorda a cadeia, então a da decisão, segundos depois, encontra tudo quente.

### Medição

Feita no Floci 2.6.0 em 23/12/2026, com um protótipo da Lambda em Go que faz o caminho inteiro (token, leitura da conexão no `process`, vaga, taxa, segredo e chamada), contra um destino local. A máquina estava carregada (carga de 7 a 12 em 8 CPUs), então os números são um teto.

| Caso                                                     | Mediana  | p95           | Pior      |
| -------------------------------------------------------- | -------- | ------------- | --------- |
| Conferência quente (30 chamadas)                         | 145 ms   | 244 ms        | 296 ms    |
| Lambda em Go a frio, com o `process` quente (4 chamadas) | 1.072 ms | não calculado | 1.805 ms  |
| Tudo a frio, com o `process` também (1 chamada)          | -        | -             | 11.680 ms |
| Para comparar: workflow vazio no Temporal (30)           | 123 ms   | 204 ms        | 334 ms    |

- **Quente**, o p95 fica na metade dos 500 ms aceitos, e o caminho pelo Temporal não seria mais rápido: ele ainda leria a conexão e o segredo.
- **A frio**, 10,9 dos 11,7 s são da partida do `process` em JVM, que não cabe nos 10 s do BFF. Qualquer caminho passaria por ela, porque todos leem a conexão no `process`. Nos stages da AWS o `process` é nativo, e a partida dele ali ainda não foi medida.

Alternativas que ficaram de fora:

- **`task` inicia um workflow curto e espera**: põe o SDK do Temporal e a VPC na Lambda do `task`, contra os ADRs 0029 e 0040, e deixa o valor no histórico.
- **Porta HTTP no container do worker**: é a de menor latência, mas expõe o container num balanceador ou põe a Lambda do `task` na VPC.
- **Mensagem com resposta pelo canal de tempo real**: respeita todos os ADRs, mas leva de 3 a 5 segundos e espalha o valor por outbox, fila e barramento.
- **Expressão sobre o corpo da resposta**: atende a API que responde 200 com erro no corpo, e pede CEL no Go ou o corpo de terceiros no `task`.

## Consequências

- **Ganhos**: o erro aparece na hora de preencher, e a decisão recusada não chega à execução; nada de novo sabe ler segredo de conexão.
- **Custos e riscos**:
  - Um segundo artefato do mesmo módulo Go e uma cadeia de consultas mais longa: `board` → `task` → `activity-worker` → `process` → `access`, além de `run` → `activity-worker`. Ela não tem ciclo, e o `process` não pode chamar o `activity-worker`.
  - Um valor que faça a API responder fora da tabela (5xx, 403, 414 ou 429) passa com aviso no modo `allow`, e também a decisão que pegue a cadeia inteira a frio. Quem não aceita isso usa `block`, e a tela diz isso ao lado da opção.
  - A API que responde 200 com o erro no corpo não é atendida.
  - O caminho configurado é visível a quem tem `processes:read`: token vai no segredo da conexão, e a tela avisa.
- **Gatilho de revisão**: uma API que só responda no corpo, um p95 acima de 500 ms ou decisões gravadas sem conferência por causa da partida a frio.
