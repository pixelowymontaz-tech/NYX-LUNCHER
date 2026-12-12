# Nyx – serwer kosmetyków

Cloudflare Worker + D1. Mod Nyx publikuje tu peleryny i skrzydła gracza i pobiera kosmetyki innych graczy z Nyxem.

- `POST /v1/publish` `{uuid, expires, key, keySignature, payload, signature}` – klucz gracza z certyfikatu Mojanga; serwer sprawdza podpis Mojanga na kluczu i podpis gracza na `payload` (`{uuid, time, nonce, data}`).
- `POST /v1/lookup` `{uuids: [...]}` – do 100 UUID, zwraca `{uuid: data}`.

Wdrożenie (z tego folderu):

```
npx wrangler login
npx wrangler d1 create nyx-cosmetics      # wpisz database_id do wrangler.toml
npx wrangler d1 execute nyx-cosmetics --remote --file schema.sql
npx wrangler deploy
```
