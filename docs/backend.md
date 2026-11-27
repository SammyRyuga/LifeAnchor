# Supabase backend development

The connected Android flow shares lunch questions and replies between separate fictional Asha and Priya accounts. The [SQL schema](../supabase/lunch-sharing.sql) is applied in the dedicated Life Anchor Supabase project in Mumbai. The Docker browser demo still uses its local store and needs no configured credentials.

## Connect Android

Use **Continue to sign in** on first launch, or open **Profile → Connected sharing** later. Sign in with the assigned fictional account. Asha asks about lunch on Home. Priya opens **Shared lunch requests** to review and save a reply, then Asha asks the same question again. Use the refresh button in the request list to check for new requests.

The preview installed on the Samsung has the project URL and publishable key configured. Other Android builds can enter those values in the app or set `LIFEANCHOR_SUPABASE_URL` and `LIFEANCHOR_SUPABASE_PUBLISHABLE_KEY` when building. Those two values identify the project and are suitable for the app. The app stores its signed-in session encrypted with Android Keystore and never stores the account password. [Supabase API keys](https://supabase.com/docs/guides/api/api-keys)

## Data flow

1. The project administrator creates two confirmed fictional accounts in Supabase Authentication and assigns each one role in the same household. A signed-in account can read its own membership.
2. When Asha confirms sharing, insert a row in `lifeanchor_lunch_questions` with the household ID, the date she asked about in IST, language (`en` or `hi`), and `sharing_confirmed: true`. PostgreSQL supplies the requesting user and timestamp and rejects a request if its date has already rolled over. Only one request per household and day is allowed.
3. Priya can read the household request and insert one row in `lifeanchor_lunch_replies` using its question ID. Send `confirmed` with a lunch time in IST, or `unconfirmed` with a null time. The database rejects future lunch times and supplies the source and recording timestamp.
4. Asha reads the same reply when she asks again. The receipt uses the recorded source and timestamp. An unconfirmed reply provides no lunch time.

Only household members can read its requests and replies. Asha can create requests and Priya can create replies. The clients use their own authenticated sessions and receive no permission to edit receipts or membership. The stored question is the lunch lookup described above, so the schema does not collect transcripts or audio. [Supabase row-level security](https://supabase.com/docs/guides/database/postgres/row-level-security)

## Verification

Run `psql -X -v ON_ERROR_STOP=1 -f test/lunch-sharing.sql` in a fresh disposable PostgreSQL database as its administrator. This test builds a stub for Auth user identity, applies the schema, and issues real SQL under the `authenticated` and `anon` database roles. Keep it separate from any existing Supabase database.

The hosted database accepted sign-in for separate fictional accounts and rejected unauthenticated access, requests without consent, and an attempt to share as Priya.
