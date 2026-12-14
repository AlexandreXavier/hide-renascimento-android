---
status: aceite
---

# A ligação de contacto abre a app só a partir do Android 15

A ligação `https://app.hideapp.uk/#contacto=<código>` (ADR-0003 da HIDE para iPhone e iPad) distingue-se das outras ligações da HIDE web só pelo fragmento. O Android só sabe filtrar por fragmento a partir do Android 15, com `<uri-relative-filter-group>` e `android:fragmentPrefix="contacto="`, por isso a HIDE para Android apanha a ligação só nessas versões. Nas anteriores, a ligação abre a HIDE web, e o código entra na app por QR ou colando-o.

## Opções consideradas

- **Filtrar só pelo domínio.** Funcionava em todas as versões, mas a app apanhava todas as ligações de `app.hideapp.uk`, e a HIDE web deixava de abrir no browser de quem tem a app instalada.
- **Um esquema próprio (`hide://`).** Rejeitado pela HIDE para iPhone e iPad: um código partilhado tem de abrir em qualquer aparelho, com ou sem app.

## Confirmado no protótipo (#10)

- No emulador Android 16, o filtro com `<uri-relative-filter-group>` e `android:fragmentPrefix="contacto="` entrega à app as ligações de contacto, também as que têm o código estragado, e mais nenhuma ligação de `app.hideapp.uk`: nem a raiz, nem outro fragmento, nem `?contacto=` na consulta, nem `http`.
- Antes do Android 15 o grupo é ignorado, e o mesmo filtro apanharia todas as ligações do domínio. Por isso o filtro está num `activity-alias` que só é ativado a partir do Android 15 (`android:enabled="@bool/opens_contact_links"`, verdadeiro só em `values-v35`). No Galaxy A40 (Android 11) a ligação abre a HIDE web.
- A app tem uma só instância (`launchMode="singleTask"`): uma ligação tocada noutra app chega à que já está aberta, e Ocultar e Extrair mantêm o que tinham.

## Consequências

- O repositório da HIDE web tem de servir `/.well-known/assetlinks.json` com a impressão digital da chave de assinatura do Google Play, que só existe no lançamento. O conteúdo está em `docs/assetlinks.md`. Até lá, o Android não verifica o domínio, e a ligação só abre a app se a pessoa ativar «Abrir links suportados» nas definições da app.
