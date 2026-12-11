# Vote service

Counts the in-app vote "Should Pixel IMS 5G become a paid app?" and shows the result, with the GitHub download numbers, on a private page.

**Stored per vote:** the answer, phone model, Android version, app version, a random number made for this vote, and when it was cast or changed. The network address is used only to limit how often one address can vote, and is not stored.

- `src/` is a Cloudflare Worker with a D1 database (`schema.sql`). It has no public address of its own.
- `front/` is the Pages project that forwards `pixelims-vote.pages.dev` to it.

```sh
npm test
npx wrangler d1 execute pixelims-vote --remote --file schema.sql
npx wrangler secret put STATS_PASSWORD   # changing it signs everyone out
npx wrangler deploy
```
