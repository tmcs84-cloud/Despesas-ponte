# Despesas Ponte — aplicação Android

Aplicação Android nativa (Kotlin + Jetpack Compose) para as despesas do T1 e do T2.
Faz no telemóvel tudo o que a folha **"Despesas T1 T2 Ponte <ano>"** faz, e grava lá diretamente:

- **Leituras**: leituras dos contadores da água e da luz (geral, T1 e T2), com o consumo calculado e o alerta da diferença da luz.
  Também tiras a foto do contador ou escolhes uma da galeria. A foto vai para a pasta das fotos no Drive e a ligação fica na folha.
- **Faturas**: escolhes o PDF (ou tiras uma foto à fatura). A aplicação **lê a fatura e preenche os campos sozinha**:
  o total a pagar da luz, da água e da internet e, na luz, as linhas todas (potência, consumos vazio/ponta/cheia,
  audiovisual, DGEG, IEC, tarifa social e oferta de permanência). Ao guardar, a fatura vai para a subpasta certa
  ("Faturas Luz", "Faturas Água" ou "Faturas Internet"), com nome do tipo "Luz janeiro 2027 - 72,64€.pdf".
  Só os e-mails dos inquilinos ficam com acesso de leitura, e a ligação fica na folha.
- **Luz**: as linhas da fatura (sem IVA), mais as "Outra linha" com nome, IVA e tipo, e os totais e as confirmações.
- **Contas**: rendas, acerto do mês anterior, quanto paga cada casa, alertas e o botão **Enviar ao T1 / T2** por WhatsApp,
  com a mesma mensagem dos botões verdes da folha.
- **Ano**: resumo do ano e contactos dos inquilinos (nome, telemóvel, e-mail).
- **Arquivo**: consulta das folhas dos anos passados (ex.: 2026), só para ver. Escolhes o ano e vês o resumo do ano
  e, mês a mês, quanto pagou cada casa, as leituras, as faturas (com o botão para as abrir), as linhas da luz e as rendas.
  Aparecem sozinhos todos os anos anteriores ao mais recente que houver no Drive.

As contas continuam a ser feitas pelas fórmulas da folha. A aplicação só escreve nas células que preenches à mão
(as verde-fortes) e nunca mexe nas fórmulas. Os dados ficam todos no teu Google Drive, por isso não se perde nada
se mudares de telemóvel. Em 2028 a aplicação encontra sozinha a folha "Despesas T1 T2 Ponte 2028".

---

## 1. Instalar a ligação à folha (uma vez, no computador)

1. Vai a <https://script.google.com> com a tua conta Google e carrega em **Novo projeto**. Dá-lhe o nome "Despesas Ponte".
2. Apaga o que lá estiver e cola o conteúdo de `apps-script/Code.gs`. Guarda.
3. À esquerda, em **Serviços**, carrega no **+**, escolhe **Drive API** e carrega em **Adicionar**. Serve para ler as faturas.
4. Em cima, escolhe a função **configurar** e carrega em **Executar**. Aceita as autorizações
   (aparece "A Google não validou esta app": carrega em *Avançadas* e depois em *Aceder a Despesas Ponte*).
   No **Registo de execução** aparece a **CHAVE SECRETA**. Copia-a.
5. Carrega em **Implementar** > **Nova implementação**. Na roda dentada, escolhe **Aplicação Web** e preenche:
   - Executar como: **Eu**
   - Quem tem acesso: **Qualquer pessoa**

   Carrega em **Implementar** e copia o **URL da aplicação Web** (acaba em `/exec`).

> "Qualquer pessoa" quer só dizer que o telemóvel consegue chegar ao script. Sem a chave secreta, o script recusa tudo.
> Não partilhes a chave com ninguém.

Se um dia mudares o código do script, vai a **Implementar > Gerir implementações**, edita a que já existe e escolhe
"Nova versão". Assim o URL fica igual.

## 2. Gerar a aplicação (APK)

### Opção A — Android Studio (no computador)
1. Instala o Android Studio: <https://developer.android.com/studio>.
2. **File > Open** e escolhe esta pasta `despesas-ponte`. Espera que acabe o "Gradle sync".
3. Liga o telemóvel por USB, com a depuração USB ligada, e carrega em ▶ **Run**.
   Também podes ir a **Build > Build App Bundle(s) / APK(s) > Build APK(s)**: o APK fica em
   `app/build/outputs/apk/`.

### Opção B — GitHub, sem instalar nada
1. Cria um repositório **privado** no GitHub e envia esta pasta para lá.
2. O GitHub gera o APK sozinho (separador **Actions** > "Gerar APK" > *Artifacts* > `DespesasPonte-apk`).
3. Descarrega o ficheiro para o telemóvel e instala-o. Tens de autorizar "instalar apps desconhecidas".

## 3. Primeira vez na aplicação

Abre a aplicação, cola o **URL** e a **chave secreta** e carrega em **Testar e guardar**.
Depois escolhe o mês com as setas lá em cima. Tudo o que escreves fica marcado "por guardar" até carregares
no botão **Guardar**.

## Ficheiros

- `apps-script/Code.gs`: o script que liga a aplicação à folha.
- `apps-script/appsscript.json`: o manifesto opcional, já com a Drive API ativada.
- `app/src/main/java/pt/ponte/despesas/`: o código da aplicação.
  - `Api.kt`: a ligação ao script.
  - `Models.kt`: os dados de um mês.
  - `AppViewModel.kt`: guardar, enviar fotos e ler faturas.
  - `ui/App.kt` e `ui/Ecras.kt`: os ecrãs.
