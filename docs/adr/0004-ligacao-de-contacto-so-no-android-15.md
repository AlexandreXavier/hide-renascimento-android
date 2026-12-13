---
status: proposto (a confirmar num protótipo no Android 15+)
---

# A ligação de contacto abre a app só a partir do Android 15

A ligação `https://app.hideapp.uk/#contacto=<código>` (ADR-0003 da HIDE para iPhone e iPad) distingue-se das outras ligações da HIDE web só pelo fragmento. O Android só sabe filtrar por fragmento a partir do Android 15, com `<uri-relative-filter-group>` e `android:fragmentPrefix="contacto="`, por isso a HIDE para Android apanha a ligação só nessas versões. Nas anteriores, a ligação abre a HIDE web, e o código entra na app por QR ou colando-o.

## Opções consideradas

- **Filtrar só pelo domínio.** Funcionava em todas as versões, mas a app apanhava todas as ligações de `app.hideapp.uk`, e a HIDE web deixava de abrir no browser de quem tem a app instalada.
- **Um esquema próprio (`hide://`).** Rejeitado pela HIDE para iPhone e iPad: um código partilhado tem de abrir em qualquer aparelho, com ou sem app.

## Consequências

- O repositório da HIDE web tem de servir `/.well-known/assetlinks.json` com a impressão digital da chave de assinatura do Google Play, que só existe no lançamento.
