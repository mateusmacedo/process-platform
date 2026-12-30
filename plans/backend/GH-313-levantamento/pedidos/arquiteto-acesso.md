# Pedido ao arquiteto: desenho do pacote do acesso (#326 e a parte do `access` da #325)

É o segundo pacote a ser feito (o "Pacote 4" do plano), e leva junto a lib da chave do passo 2.3. A segunda rodada da #365 depende dele. Valem as `regras-comuns.md`: sem código, escrita só em `plans/backend/GH-313-levantamento/`.

Entregar `desenho-acesso.md`, com:

1. **Lib da chave e do recibo**: a comparação das cinco cópias de hoje (`board`, `run`, `task`, `integration` e `process`), o que é igual, o que difere e por quê; a API da lib, a tabela e a validade do recibo, a repetição com corpo diferente e duas tentativas ao mesmo tempo. Dizer o que os outros serviços mudariam depois, sem incluir isso no pacote.
2. **Rotas do `access`**: cada rota de gravação, com `POST`, `PUT`, `PATCH` e `DELETE`, dizendo se leva a chave ou entra na lista que a dispensa, com o motivo; o convite, que também cria a conta no Cognito, na repetição depois de uma queda no meio; o contrato, o BFF e o painel, com a mesma chave na nova tentativa.
3. **A rota nova da #365** (`PUT /me/recent-workspaces/{workspaceId}`, em `desenho-espaco-ativo.md`): deixar o encaixe previsto na lib.
4. **Erros do `access`**: a tradução comum de `401`, `403` e `503` nos cinco `AccessGrants`, onde ela mora, o que cada consumidor de fila faz e o texto de cada caso na tela. Incluir o pedido em voo durante a saída da pessoa.
5. **Checagem da esteira** que reprova rota de gravação sem a chave e fora da lista, e o que ela faz com os serviços que ainda não a cumprem.
6. **Observabilidade**: medida e alerta da indisponibilidade, e o log da recusa e da repetição.
7. **Divisão do trabalho** por papel, com listas exclusivas de arquivos, a ordem, a validação de cada passo e o cruzamento com o pacote 1 (`AccessGrants`, `packages/machine-client`, `packages/rest-errors` e o contrato do `access`).
8. **Dúvidas** que só o mantenedor resolve, com opções e recomendação.

Confira cada afirmação no código, com `arquivo:linha`. O que ficar sem prova, escreva "não conferido". No desenho anterior, os erros vieram de três hábitos: afirmar que uma classe pode mudar de módulo sem olhar o construtor dela, não procurar todos os chamadores de um método e não conferir os endereços do ambiente local.
