# Pedido P10: segredos, configuração e sinais dos fornecedores (#277, devops)

Leia inteiros: `regras-comuns.md`, `../desenho-adaptadores.md` (seções 5 e 6), `../retornos/adaptadores-p8-qa.md` (nomes das medidas) e a parte final de `adaptadores-p9-backend.md`.

## Arquivos exclusivos

`apps/backend/assistance/consumer/serverless.yml`, `infra/terraform/modules/observability-stack/**`, `infra/terraform/envs/local/data/**` (só se faltar parâmetro) e a configuração do Collector que lista atributos, se ela não ler `span-attributes.json`.

## Entregar

1. **`serverless.yml`**: só na função das sugestões (a que chama o fornecedor; a do inbox não recebe nada disto): `ASSISTANCE_OPENAI_KEY_SECRET_ARN` e `ASSISTANCE_ANTHROPIC_KEY_SECRET_ARN`, dos parâmetros `assistance/{openai,anthropic}-key/secret-arn`; o modo, os modelos e os preços pelo SSM em `assistance-consumer/config/*`, com padrão `deterministic` no modo e vazio nos demais; `secretsmanager:GetSecretValue` só nos dois ARNs. Nenhum valor de segredo em lugar nenhum. O padrão continua sem chamar fornecedor.
2. **Painel da IA**: voltas por fornecedor e estado, tempo (p50 e p95), tokens por tipo (`input` já inclui o cache: não somar os quatro), custo por fornecedor e aberturas do disjuntor. As medidas novas: `ProviderTurns`, `ProviderTurnMillis`, `ProviderTokens`, `ProviderCostMicros`, `ProviderCircuitOpen`; `Provider`, `Status` e `Kind` são propriedades da linha, e não dimensões.
3. **Alerta** de fornecedor indisponível: `ProviderCircuitOpen` maior que zero por fornecedor em 5 minutos, com texto que diz o que fazer; e de configuração (`Status` `MISCONFIGURED` maior que zero). Siga o formato dos alertas vizinhos.
4. **Testes** `terraform test` primeiro, com a falha vista, depois o código. `terraform fmt`, `validate` e `test` rodam na máquina (são leves).
5. Os atributos novos do span no Collector, se a lista dele não for lida de `packages/contracts/telemetry/span-attributes.json` (o backend acrescenta nesse arquivo).

## Regras

- Nada de `apply`, deploy, Floci, gradle, `nx`, build nem conta AWS. Não toque em `consumer/src/**` nem em `consumer/build.gradle`: outro agente escreve lá.
- Retorno em `../retornos/adaptadores-p10-devops.md`, com cada decisão (opções, escolhida, porquê), os sinais e onde aparecem, e o que não foi conferido.
