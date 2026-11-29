# Supabase backend development

The connected Android flow shares everyday questions and replies between two accounts in a household. The [original check-in schema](../supabase/lunch-sharing.sql), [display names](../supabase/household-names.sql), [household pairing](../supabase/household-pairing.sql), [invitation preview](../supabase/invitation-preview.sql), [invitation details](../supabase/invitation-details.sql), and [shared questions](../supabase/shared-questions.sql) are applied in that order in the LifeAnchor Supabase project in Mumbai. The Docker browser version uses its local store and needs no configured credentials.

## Connect Android

RC 4 stores new local activities against the selected local zone. Records without a zone retain their original India interpretation. Connected requests and the browser demo keep the existing India household day and storage contracts. When the phone’s local date differs from the household date, the Home screen keeps local assistance available and explains why the connected lookup is unavailable. There are no production database or Auth configuration changes for this candidate.

Android offers **Create account** and **Log in** through Family sharing. A phone profile can reach Home, Remember, My day, Guide and Family space offline. Connected accounts select a separate local SQLite database, preferences, recordings and reminder settings. Sign-out returns to the phone profile. An expired session keeps its own local space if the installation has a stable account identity.

The published release uses immediate registration with **Confirm email** off. This setting allows an account without proof that the registrant can receive email at the address. The stabilization branch supports the **Confirm email** flow. Android asks the person to follow the confirmation link and return to log in when Supabase creates the account without a session. [Supabase password auth](https://supabase.com/docs/guides/auth/passwords)

To change the hosted setting, first verify delivery, expiry, resend behavior, and sign-in in an isolated project using synthetic accounts. Configure **Authentication → URL Configuration → Site URL** with a trusted HTTPS landing page, review the confirmation template, and verify the project’s approved mail transport. After owner approval, enable **Confirm email** under the Email provider and repeat the two-account invitation smoke test. Treat previously auto-confirmed accounts as having unverified email ownership until there is a separate remediation plan. [Supabase custom SMTP](https://supabase.com/docs/guides/auth/auth-smtp)

Android can use a six-digit recovery code from the person’s verified inbox. The request uses the app’s configured project and gives the same success message for any syntactically valid address. The app exchanges the code with Supabase Auth and uses the resulting access token for the password change. It does not save the recovery session or register any recovery deep link.

The recovery entry remains off by default. Before enabling it for a hosted build, obtain approval for the project’s **Reset password** email template, configure the template to send `{{ .Token }}`, and verify the six-digit code and approved mail transport with synthetic accounts in staging. Build with the approved project URL, its publishable key and `LIFEANCHOR_RECOVERY_CODES=true` only once that contract is in place. The QA release uses the default off setting. [Supabase email templates](https://supabase.com/docs/guides/auth/auth-email-templates#template-variables)

Version 1.2.5 used one local database across sign-ins and stored no ownership link. The upgraded app keeps those files in place in the phone profile. A connected account opens its own local space. Sign out from Family sharing to return to the phone profile and find earlier records. Testing this path with live accounts on a physical phone remains pending.

The Android review screen shows **Invited by** after checking the invitation for the signed-in recipient. The preview returns the sender’s display name, selected profile portrait, and expiry. Profile portraits are built into the app. The account stores a preset identifier for display, and role checks use household membership. The invitation is consumed when the recipient chooses **Join family**.

An unpaired account chooses **Family starter** to start a family or **Trusted person** to use an invitation. The starter opens **Invite someone you trust** to show a QR code. The trusted person scans it or enters the code, reviews the invitation, and confirms with **Join family**. Each invitation works once, expires after 24 hours, and replaces the previous invitation. **Profile** and **Family sharing** show the assigned role.

Public QA requires the approved project URL and its client `sb_publishable_` key through `LIFEANCHOR_SUPABASE_URL` and `LIFEANCHOR_SUPABASE_PUBLISHABLE_KEY` at build time. The existing client values were checked against the read-only Auth settings endpoint before building RC 3. Local-only builds show a friendly availability message. To run an isolated debug build, set `LIFEANCHOR_INTERNAL_BACKEND=true`. This explicit debug mode supports a loopback test server and exposes technical fields only if no preset is supplied. Keep privileged credentials out of build inputs. The app stores its signed-in session encrypted with Android Keystore and never stores the account password. [Supabase API keys](https://supabase.com/docs/guides/api/api-keys)

## Data flow

1. Pair two signed-in accounts through **Family sharing**. Each account chooses the name to show on its records. A signed-in account can read its own membership.
2. The person asking checks the text and chooses **Share question**. For everyday questions, the request stores that text and a matching key for the item, activity, or appointment. PostgreSQL adds the sender and timestamp and rejects a request if the IST date has rolled over. A household can share multiple distinct questions per day.
3. The trusted person can save one confirmed answer or choose **I can’t confirm**. PostgreSQL records the trusted person’s display name and the reply timestamp. The original check-ins retain their structured time and validation, and appear in the same inbox.
4. Asking the same question again reads its saved reply, with the source and timestamp shown in the app.

Household members can read the household’s requests and replies. Their roles control who can ask and who can reply. Android uses the signed-in account’s session. PostgreSQL stores the confirmed question text and reply. Saved memories, activity logs, routines, and microphone audio stay on the phone. [Supabase row-level security](https://supabase.com/docs/guides/database/postgres/row-level-security)

## Verification

Run `psql -X -v ON_ERROR_STOP=1 -f test/lunch-sharing.sql` in a fresh disposable PostgreSQL database as its administrator. This test builds a stub for Auth user identity, applies the schema, and issues real SQL under the `authenticated` and `anon` database roles. Keep it separate from any existing Supabase database.

The hosted API passed checks with isolated QA accounts for sign-in, consent, named replies, duplicate rejection, and access from another household. Local PostgreSQL checks also passed household creation, one-use invitations, and role enforcement.

The signed Samsung test build showed sign-up and login only on the final welcome screen. A new hosted account reached the family role chooser, and Supabase recorded no confirmation email. On the phone, password fields were masked, password login reached the role chooser after sign-out, and reopening the app restored the signed-in session.
