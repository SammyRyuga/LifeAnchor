# Supabase backend development

The connected Android flow shares lunch questions and replies between two accounts in a household. The [lunch schema](../supabase/lunch-sharing.sql), [display names](../supabase/household-names.sql), [household pairing](../supabase/household-pairing.sql), and [invitation preview](../supabase/invitation-preview.sql) are applied in that order in the Life Anchor Supabase project in Mumbai. The Docker browser version uses its local store and needs no configured credentials.

## Connect Android

**Sign up** creates a local profile. For sharing between phones, the project administrator provisions two already-confirmed accounts. Choose **Sign in** on the last welcome screen or from **Profile → Connected sharing**. The person asking questions starts a family and opens **Invite someone you trust** to show an invitation. The trusted person uses **Scan a family invitation** in Life Anchor or enters the code manually, signs in to their own account, and confirms with **Join family**. Each invitation works once, expires after 24 hours, and replaces the previous invitation. Email-based account registration is deferred.

The updated Android review screen shows **Invited by** after checking the invitation for a signed-in, confirmed recipient. The preview returns the sender’s display name. The invitation is consumed when the recipient chooses **Join family**.

Sign-in guides an unpaired account toward starting a family or using an invitation. An account that already belongs to a family keeps its assigned role. **Profile** and **Connected sharing** show **Family starter** or **Trusted person** once setup is complete.

The preview installed on the Samsung has the project URL and publishable key configured. Other Android builds can enter those values in the app or set `LIFEANCHOR_SUPABASE_URL` and `LIFEANCHOR_SUPABASE_PUBLISHABLE_KEY` when building. Those two values identify the project and are suitable for the app. The app stores its signed-in session encrypted with Android Keystore and never stores the account password. [Supabase API keys](https://supabase.com/docs/guides/api/api-keys)

## Data flow

1. Pair two confirmed accounts through **Connected sharing**. Each account chooses the name to show on its records. A signed-in account can read its own membership.
2. The person asking chooses **Share question**. The request records the household, the date in IST, and the language. PostgreSQL supplies the user and timestamp and rejects a request if the date has already rolled over. One request is allowed per household and day.
3. The trusted person can read the household request and insert one row in `lifeanchor_lunch_replies` using its question ID. Send `confirmed` with a lunch time in IST, or `unconfirmed` with a null time. The database rejects future lunch times and records the trusted person’s display name and the reply timestamp.
4. Asking the same question again reads the saved reply. The receipt shows its source and timestamp. An unconfirmed reply provides no lunch time.

Household members can read the household’s requests and replies. Their roles control who can ask and who can reply. Android uses the signed-in account’s session. PostgreSQL stores the lunch request and reply data without transcripts or audio. [Supabase row-level security](https://supabase.com/docs/guides/database/postgres/row-level-security)

## Verification

Run `psql -X -v ON_ERROR_STOP=1 -f test/lunch-sharing.sql` in a fresh disposable PostgreSQL database as its administrator. This test builds a stub for Auth user identity, applies the schema, and issues real SQL under the `authenticated` and `anon` database roles. Keep it separate from any existing Supabase database.

The hosted API passed checks with isolated QA accounts for sign-in, consent, named replies, duplicate rejection, and access from another household. Local PostgreSQL checks also passed household creation, one-use invitations, and role enforcement.
