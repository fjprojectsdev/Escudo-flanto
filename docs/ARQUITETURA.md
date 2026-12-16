# Arquitetura do Escudo Flanto

## Ideia central

A decisão de tocar, silenciar ou rejeitar é uma **função pura**
(`Rules.decide`) que recebe número normalizado, se é contato salvo, a
configuração, as listas e o horário, e devolve ação e motivo. Todo o resto
do app é encanamento Android em volta dessa função. Isso permite 193 testes
de lógica rodando em JVM comum, sem emulador e sem ligação real.

## Fluxo de uma ligação

1. **Triagem** (`ScreeningService`, `CallScreeningService`): o Android
   chama antes de tocar. O serviço normaliza o número, confere a agenda
   (`ContactLookup`), lê regras e listas do `Store` e responde na hora:
   permitir, silenciar ou rejeitar sem notificação. O bloqueio é registrado
   em memória de forma síncrona **antes** da resposta, para a limpeza de
   notificação conhecer o número mesmo se o alerta nascer primeiro.
   Diagnóstico e histórico são gravados depois de responder, de forma
   assíncrona: com o processo frio, gravar em disco antes já estourou o
   prazo de triagem e a tela de chamada apareceu.
2. **Telefone padrão** (`EscudoInCallService`, `InCallService` com UI e
   toque próprios): segunda barreira. Quem decide se a ligação é recebida
   ou feita pelo dono é a **direção** informada pelo Android, não o estado
   da ligação. Estado desconhecido de não contato passa pela regra e é
   rejeitado; contato, lista branca e emergência tocam; ligação já em
   curso nunca é derrubada. Toque e vibração só para quem pode.
3. **Limpeza de notificação** (`EscudoNotificationListener` +
   `MissedCallCleaner`): o discador do fabricante pode postar "chamada
   perdida" mesmo com o bloqueio, às vezes muito depois. A lista de
   bloqueados recentes vale **12 horas** para casar essa notificação
   tardia. Reconferências em 1, 3, 8, 20, 60, 180 e 600 segundos,
   varredura após cada bloqueio, ao reconectar o ouvinte e ao abrir o app.
   Só cancela notificação de chamada perdida cujo texto cita número
   bloqueado; o diagnóstico guarda pacote, categoria e o que a limpeza
   fez, sem guardar texto nem número da notificação.

## Insistência sem duplicidade

A mesma ligação é decidida duas vezes, uma em cada barreira. O registro de
ligação recente guarda **qual barreira registrou**. Registro da outra
barreira só conta como insistência depois de 90 segundos; da mesma
barreira, após 1 segundo. Sem isso, a segunda barreira enxergaria a
primeira como "insistiu" e liberaria o spam que a triagem rejeitou.

## Normalização de número brasileiro

`Rules.normalize` reduz as apresentações reais a `DDD + número`:

- `0 + DDD + celular` (zero de tronco);
- `0 + operadora + DDD + número` (código de seleção de prestadora);
- `+55 + DDD + número` e `0055 ...`;
- nono dígito duplicado na apresentação, que vira DDD + 10 dígitos
  começando com 99 e precisa ser desfeito;
- número local sem DDD, que só casa dentro do mesmo DDD e nunca libera
  outro DDD pelo sufixo.

Faixa bloqueada é prefixo sobre o número normalizado, e vence contato
salvo: se a faixa inteira é telemarketing, estar na agenda não salva.
Lista branca vence faixa bloqueada. Emergência vence tudo e nunca cai.

## Persistência

`Store` usa `SharedPreferences` com armazenamento protegido do aparelho
para os serviços funcionarem antes do primeiro desbloqueio
(`directBootAware`). Sem banco, sem arquivo solto, sem backup
(`allowBackup=false`). Escrita da lista de bloqueados recentes tem trava,
porque triagem e telefone padrão registram ao mesmo tempo em rajada.

## Interface

`MainActivity` monta as 4 abas em código, sem layout XML nem AndroidX.
A ativação é guiada um item por toque, e o diagnóstico mostra o estado
real de cada papel e acesso. Regra de honestidade da tela: se o papel de
triagem estiver inativo, o topo fica vermelho dizendo que nada será
bloqueado, em vez de fingir proteção.

## O que não tem, de propósito

- **Sem internet**: sem atualização online de regras, sem lista comunitária.
  O aprendizado de faixas é local, por aparelho e região.
- **Sem gravação de recado**: limitação do Android; quem anota é a caixa
  postal da operadora.
- **Sem denúncia automática**: o Não Me Perturbe exige cadastro com login;
  o app copia o número e abre o site.
- **Sem Gradle/AndroidX**: build com `javac`, `aapt2`, `d8` e `apksigner`
  direto, para qualquer pessoa ler o processo inteiro em um script só.
