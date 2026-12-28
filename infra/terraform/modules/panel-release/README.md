# Módulo `panel-release`

Decide qual modo do painel e qual versão vão ao ar a cada aplicação do env `backoffice` ([ADR 0050](../../../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)). Não cria recurso: recebe o que foi pedido e o que está registrado no SSM, e devolve o que o env sobe e o que ele registra no fim.

| Pedido                       | Modo            | Versão       | Versão anterior         |
| ---------------------------- | --------------- | ------------ | ----------------------- |
| nada                         | a registrada    | a registrada | a registrada            |
| modo de desenvolvimento      | desenvolvimento | a registrada | a registrada            |
| produção com uma versão nova | produção        | a pedida     | a que estava registrada |
| produção com a versão no ar  | produção        | a mesma      | a registrada            |

- Sem registro, o modo é o de desenvolvimento.
- A versão pedida precisa estar no ECR; se não está, o plano falha antes de mudar qualquer coisa. A anterior que já saiu do ECR vira nula, e a troca sobe sem os arquivos dela.
- O `record` só pode ser gravado depois que a versão responde: quem o grava é o env, no fim da aplicação.
