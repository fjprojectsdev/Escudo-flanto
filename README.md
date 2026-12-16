# Escudo Flanto

App Android, em Java puro e sem Gradle, que bloqueia ligações de spam e
telemarketing **antes de tocar**: sem tela de chamada, sem toque, sem
vibração e sem notificação de chamada perdida.

Tudo roda no próprio celular. O app **não pede permissão de internet**,
não tem conta, não envia número nenhum para servidor e não usa biblioteca
de terceiros. É o app pessoal do Flanto, publicado aqui para amigos
desenvolvedores estudarem, adaptarem e contribuírem.

Versão atual do código: **3.1** (`versionCode 14`, pacote `br.flanto.escudo`,
Android 10 ou mais novo).

## Como ele bloqueia: duas barreiras

```text
Ligação chega
     |
     v
[1] Triagem (CallScreeningService)  -> decide em milissegundos
     |                                   contato/lista branca/emergência: toca
     |                                   spam/desconhecido: rejeita sem tocar
     v
[2] Telefone padrão (InCallService) -> dono da tela de chamada
                                        rejeita na chegada o que escapar,
                                        toca e vibra só para quem pode
     |
     v
Limpeza: apaga a notificação de "chamada perdida" que o discador do
fabricante postar depois, mesmo horas depois (janela de 12 horas)
```

Só a triagem não basta: quem manda na tela de chamada e no alerta de
chamada perdida é o discador do fabricante, e alguns mostram a tela mesmo
com a rejeição. Por isso o Escudo também vira o **app de telefone padrão**
(segunda barreira) e tem um **ouvinte de notificações** que limpa o alerta
de perdida do spam bloqueado.

## O que faz

- **Proteção total** (padrão): número fora da agenda, da lista branca e da
  emergência é rejeitado sem tocar. Contato salvo sempre toca.
- **Faixas bloqueadas por prefixo**: todo número que começa com o prefixo
  cai. Instalação nova nasce só com o `0303` nacional, removível.
- **Aprendizado local**: 4 números distintos bloqueados com o mesmo começo
  em 7 dias viram faixa aprendida, removível e sem voltar sozinha. Botão
  opcional aprende com o histórico de ligações do próprio celular (90 dias,
  ignora contato salvo e ligação atendida).
- **Lista branca e lista de emergência**: emergência toca até no modo
  Recados e na madrugada silenciosa. Número de emergência nunca é bloqueado.
- **Modos**: só contatos, só silenciar, Recados (bloqueia tudo, cai na caixa
  postal da operadora), madrugada silenciosa configurável, número oculto e
  internacional configuráveis, desconhecido que insiste em poucos minutos
  pode passar (opcional, desligado, nunca libera faixa bloqueada).
- **Histórico pesquisável** com o motivo de cada decisão, relatório do dia,
  estatística da faixa que mais tenta e do horário de pico.
- **Denúncia com um toque**: copia o número e abre o Não Me Perturbe.
  Exporta e compartilha relatório, backup e restauração das regras em texto.
- **Simulação completa** sem ligação real e diagnóstico honesto na tela:
  papel de triagem ativo ou não, telefone padrão, bateria, última decisão
  e tempo de resposta. Se o Android não chamou o Escudo, a tela diz.

## Telas

Quatro abas, identidade Flanto (fundo azul-marinho bem escuro, gradiente
ciano para magenta, cartões arredondados):

| Aba | O que tem |
| --- | --- |
| **Início** | Estado da proteção em letras grandes, botão principal, diagnóstico dos acessos, atalhos de ativação guiada |
| **Bloqueadas** | Histórico agrupado por número, busca, motivo de cada bloqueio, copiar resumo |
| **Regras** | Faixas bloqueadas, lista branca, emergência, modos, madrugada, aprendizado |
| **Ajustes** | Acessos um a um, detalhes técnicos da limpeza de notificações, backup das regras, simulação |

> As capturas de tela do aparelho real não entram neste repositório porque
> o histórico mostra números de verdade. A descrição acima e o código da
> `MainActivity` mostram a estrutura completa das telas.

## Arquitetura

Java puro, sem AndroidX, sem Gradle. A decisão é uma função pura e testável
(`Rules.decide`), separada de todo o resto:

```text
app/src/main/java/br/flanto/escudo/
  Rules.java                     lógica pura: normalização de número BR,
                                 decisão tocar/silenciar/rejeitar, faixas,
                                 insistência, casamento de notificação
  Store.java                     persistência local (SharedPreferences):
                                 regras, listas, histórico, diagnóstico
  ScreeningService.java          1ª barreira: CallScreeningService
  EscudoInCallService.java       2ª barreira: InCallService do telefone padrão
  EscudoNotificationListener.java ouvinte que apaga alerta de perdida do spam
  MissedCallCleaner.java         varreduras e reconferências da limpeza
  ContactLookup.java             confere se o número está na agenda
  MainActivity.java              interface (4 abas) e ativação guiada
  DialerActivity.java            discador próprio (exigência do papel)
  CallActivity.java              tela de chamada própria
  CallActionReceiver.java        ações da notificação de chamada
test/RulesTest.java              193 testes da lógica, sem ligação real
tools/make_icon.py               gera os PNGs do ícone/logo (Pillow)
build.sh                         testes + aapt2 + javac + d8 + apksigner
docs/                            arquitetura, permissões e privacidade
```

Detalhes em [docs/ARQUITETURA.md](docs/ARQUITETURA.md) e
[docs/PERMISSOES-E-PRIVACIDADE.md](docs/PERMISSOES-E-PRIVACIDADE.md).

### Normalização de número brasileiro

A parte mais traiçoeira. O mesmo número chega como `0 + DDD + celular`,
`0 + operadora + DDD + número`, `+55 ...`, com nono dígito duplicado na
apresentação, ou só o número local. `Rules.normalize` reduz tudo a
`DDD + número` antes de qualquer comparação, e os testes cobrem cada
formato com números fictícios claramente inventados (`90000-000x`).

## Permissões e por quê

| Permissão / papel | Para quê |
| --- | --- |
| Papel de triagem (`CallScreeningService`) | Decidir antes de tocar (1ª barreira) |
| Papel de telefone padrão (`ROLE_DIALER`) | Ser dono da tela de chamada (2ª barreira) |
| `READ_CONTACTS` | Saber quem está salvo na agenda (contato sempre toca) |
| `READ_PHONE_STATE`, `ANSWER_PHONE_CALLS` | Receber e rejeitar a ligação |
| `CALL_PHONE` | Discador próprio, exigência do papel de telefone |
| `READ_CALL_LOG` / `WRITE_CALL_LOG` | Aprender faixas do histórico e limpar linhas de spam |
| Acesso a notificações | Apagar o alerta de chamada perdida do spam |
| `POST_NOTIFICATIONS`, `VIBRATE`, `USE_FULL_SCREEN_INTENT` | Avisar e mostrar só ligação permitida |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Bateria otimizada mata o processo e atrasa o bloqueio |

**Sem `INTERNET`.** Nada sai do celular: sem servidor, sem analytics, sem
atualização online de regras (limite assumido do desenho). Backup do app
desligado (`allowBackup=false`).

## Build

Requer JDK 17 e Android SDK com `platforms;android-34` e
`build-tools;34.0.0`:

```bash
ANDROID_HOME=~/android-sdk ./build.sh
```

O script roda os 193 testes da lógica, compila e empacota. Para assinar,
nenhuma senha fica no repositório; use variáveis de ambiente:

```bash
export ESCUDO_KEYSTORE=/caminho/para/sua.keystore
export ESCUDO_KEYSTORE_PASSWORD='sua-senha'
./build.sh
```

Sem keystore próprio, gere um de desenvolvimento:

```bash
ESCUDO_DEV_KEYSTORE=1 ESCUDO_KEYSTORE_PASSWORD='troque-isto' ./build.sh
```

Atenção: APK assinado com outra chave **não atualiza** o APK oficial por
cima, o Android recusa. Desinstale antes ou use outro `applicationId`.
Keystore e senha nunca entram no Git (veja `.gitignore`).

Os recursos visuais deste repositório são vetoriais (XML), para um clone
limpo compilar sem binários. O ícone/logo em PNG do APK oficial é gerado
por `python3 tools/make_icon.py` (requer Pillow).

Só os testes, sem SDK:

```bash
javac -encoding UTF-8 -d /tmp/escudo-test \
  app/src/main/java/br/flanto/escudo/Rules.java test/RulesTest.java
java -cp /tmp/escudo-test br.flanto.escudo.RulesTest
```

## Instalar e ativar

1. Instale o APK e abra o Escudo Flanto.
2. Siga a ativação guiada, um toque por item: contatos, telefone padrão,
   triagem, acesso a notificações e bateria sem restrição.
3. O topo da tela mostra **Proteção ativa** quando está tudo de pé.
   Se algum papel faltar, a tela diz em vermelho o que falta, porque sem
   o papel de triagem o Android nem chama o app.

Limites reais: ligação de emergência sempre usa o discador do sistema, e
bloqueio na rede, antes de chegar ao celular, só a operadora faz. Bons
complementos: bloqueio de telemarketing da operadora e o cadastro no
[Não Me Perturbe](https://www.naomeperturbe.com.br/).

## Segurança

- Nenhum segredo, keystore, senha, APK ou número pessoal neste repositório.
  Os números dos testes e comentários são fictícios (`90000-000x`).
- Achou uma falha? Veja [SECURITY.md](SECURITY.md). Não abra issue pública
  com número de telefone de verdade.

## Contribuir

Veja [CONTRIBUTING.md](CONTRIBUTING.md). Resumo: mudança na lógica vem com
teste em `test/RulesTest.java`, número de exemplo sempre fictício, e nada
de permissão nova sem explicar o porquê no README.

## Licença

[MIT](LICENSE). Use, adapte e compartilhe, mantendo o aviso de copyright.
