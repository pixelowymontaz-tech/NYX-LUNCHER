# Nyx – serwer kosmetyków

Cloudflare Worker + D1. Mod Nyx publikuje tu peleryny i skrzydła gracza i pobiera kosmetyki innych graczy z Nyxem.

- `POST /v1/publish` `{name, serverId, data}` – po `join` w sessionserver Mojang; serwer sprawdza `hasJoined`.
- `POST /v1/lookup` `{uuids: [...]}` – do 100 UUID, zwraca `{uuid: data}`.

Wdrożenie (z tego folderu):

```
npx wrangler login
npx wrangler d1 create nyx-cosmetics      # wpisz database_id do wrangler.toml
npx wrangler d1 execute nyx-cosmetics --remote --file schema.sql
npx wrangler deploy
```
