# ☕ Coffeedar

Seu diário de cafés — aquele grupo do WhatsApp virou app.

Cada lugar que você visita (cafeteria, padaria, restaurante...) é **um lugar só no
app**, mesmo que você vá dez vezes: cada ida vira uma **visita** com foto, o que você
pediu naquele dia, o que achou, nota e — o mais importante — **se você voltaria**.

A estrutura é a do Letterboxd: o **lugar** é o filme, cada ida é um **log**. Três abas —
**Diário** (seus logs em ordem), **Lugares** (a página de cada café, com as infos dele e
todos os seus logs) e **Quero ir** (os que te indicaram e você ainda não foi).

Tudo fica **offline, no seu celular**. Nenhum dado é enviado para lugar nenhum.

## O que dá pra fazer

- 📔 **Diário** — todos os seus logs em ordem cronológica, como um feed
- 🧾 **Página do lugar** — capa escolhida por você, descrição, endereço, mapa, nota média
  e o histórico completo das suas idas
- 🔎 **Ao logar, você escolhe o lugar** numa busca (ou cria um novo ali mesmo) — por isso
  não nascem dois "Dona" 
- 🔖 **Quero ir** — lista dos lugares indicados; quando você registra a primeira visita,
  ele sai da lista sozinho
- 📸 **Fotos** — tirar na hora pela câmera ou escolher da galeria (várias por lugar)
- ☕ **O que eu pedi** — capuccino, pão de queijo, o que for
- 💭 **O que eu achei** — texto livre pras suas impressões
- ⭐ **Nota de 1 a 5 estrelas**
- 💚 **Eu voltaria?** — Voltaria / Talvez / Não voltaria
- 📍 **Localização** — botão "estou aqui agora" pega o GPS e tenta descobrir o endereço;
  depois é só tocar em "Abrir no mapa" pra achar o lugar de novo
- 🗺️ **Vindo do Google Maps** — no Maps, toque em **Compartilhar** e escolha o Coffeedar:
  o lugar chega com nome e endereço preenchidos, direto na lista "Quero ir"
- 💰 Quanto custou e a data da visita
- 🔎 **Busca e filtros** — procure por nome, pedido ou anotação; filtre pelos lugares
  que valem a volta
- 📤 **Compartilhar** — manda o resumo + foto direto no WhatsApp
- 📥 **Importar a conversa do WhatsApp** — exporte o grupo com mídia e o app lê o `.zip`
  direto no celular, separa cada post (foto + o que você escreveu) e já cria as visitas
- 💾 **Backup** — exporta tudo num `.zip` **com as fotos dentro** e importa de volta quando
  trocar de celular (também lê os backups antigos, em JSON)

## Como trazer o histórico do grupo do WhatsApp

1. No WhatsApp: abra o grupo → toque no **nome do grupo** → role até o fim →
   **Exportar conversa** → **Incluir mídia**
2. Salve o `.zip` no celular (Arquivos, Downloads, Drive — onde preferir)
3. No Coffeedar: menu **⋮** → **Importar conversa do WhatsApp** → escolha o `.zip`
4. O app mostra **o que entendeu de cada post** — confira o nome do lugar, desmarque o
   que não for café e toque em **Importar**

**O nome do lugar** é procurado na ordem em que a gente costuma escrever no grupo:
primeiro a legenda da foto, depois a mensagem logo antes dela, depois a logo depois.
Se nenhuma delas parecer nome de lugar, o campo fica **em branco** de propósito — é
melhor você digitar do que o app chutar um pedaço da resenha.

Também são lidos: o que você pediu, nota (`4/5`, `nota 8`, ⭐⭐⭐⭐), preço (`R$ 25` ou
`9 reais`), tipo do lugar e o veredito ("voltaria", "vale a pena", "não voltaria",
"péssimo"). O texto do post inteiro vai para "o que eu achei".

**Posts do mesmo lugar viram visitas do mesmo lugar**: se o nome bater (ignorando
acento e maiúscula), tudo entra num cadastro só. Na tela de revisão dá para renomear —
e renomear dois posts igual é justamente como você junta "Donna" e "Dona cafés especiais".
Posts que são só indicação ("Laure café", "ir") entram como **Quero ir**; dá para
alternar entre "Já fui" e "Quero ir" em cada um.

Nada é salvo antes de você confirmar.

> Se o grupo tiver mais gente, o app detecta quem mais postou foto e já começa por essa
> pessoa; dá para trocar de autor na própria tela de revisão.

## Como instalar o APK no celular

O APK é gerado automaticamente pelo GitHub Actions a cada push.

1. Abra a aba **Actions** deste repositório no GitHub
2. Clique na execução mais recente do workflow **Build APK**
3. Baixe o artefato **coffeedar-apk** (é um `.zip`)
4. Descompacte e transfira o `app-debug.apk` para o celular
5. No celular, abra o arquivo e permita **"instalar de fontes desconhecidas"**
   quando o Android perguntar

> O APK é assinado com a chave de debug do Android — perfeito para uso pessoal.
> Para publicar na Play Store seria preciso uma chave de release própria.

## Rodar/compilar localmente

Precisa do Android Studio (ou do Android SDK + JDK 17):

```bash
./gradlew assembleDebug
# APK em app/build/outputs/apk/debug/app-debug.apk
```

## Como foi feito

- **Kotlin** + **Jetpack Compose** (Material 3), tema com cara de café
- Dados guardados em um único **JSON** no armazenamento privado do app; fotos em
  `filesDir/fotos` — sem servidor, sem conta, sem internet
- Localização via `LocationManager` + `Geocoder` do próprio Android (sem Google Play Services,
  sem chave de API)
- `minSdk 24` (Android 7.0) · `targetSdk 34`

### Estrutura

| Arquivo | O que faz |
| --- | --- |
| `Model.kt` | `Place` (o lugar), `Visit` (cada ida) e o veredito |
| `Store.kt` | Salva/carrega os JSON, migra o formato antigo, fotos e backups |
| `CoffeedarViewModel.kt` | Estado das telas, abas, busca, filtros e importação |
| `WhatsAppImport.kt` | Lê o `.zip` exportado, interpreta a conversa e sugere lugares/visitas |
| `MapsShare.kt` | Entende o texto que o Google Maps compartilha |
| `ImportScreen.kt` | Tela de revisão antes de importar |
| `ListScreen.kt` | Abas "Já fui" / "Quero ir", busca, filtros e resumo |
| `PlaceScreen.kt` | A página do lugar: infos, capa e todos os logs |
| `VisitEditScreen.kt` | Formulário de um log, com o seletor de lugar |
| `PlaceEditScreen.kt` | Cadastro do lugar (e do "Quero ir") |
| `LocationUtils.kt` | GPS, endereço e abrir no mapa |
| `Theme.kt` | Cores e tipografia |
