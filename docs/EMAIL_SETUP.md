# E-mail setup (codes, 2FA and password reset)

Rulvix sends 6-digit codes by e-mail for: **Forgot password > Email me a code**, **Security > Email code** (second step) and nothing else.
Supabase sends those e-mails, so Supabase needs an SMTP server. Its built-in mailer only works for your own team members and is heavily
limited, so use **Brevo** (free plan: 300 e-mails per day).

> Everything below is outside the app. Menu names in Brevo and Supabase change from time to time; if a name differs, look for the closest one.

## 1. Brevo (SMTP)

1. Create a free account at <https://www.brevo.com>.
2. Open **Senders, Domains & Dedicated IPs** and add a **sender** (the address that will appear as "From"), then confirm the e-mail Brevo sends you.
   - Best: authenticate your own domain (add the DKIM/SPF records Brevo shows). Without a domain, mail sent "from" a Gmail address often lands in spam.
3. Open **SMTP & API > SMTP**. Brevo may ask you to activate SMTP first (it can require contacting Brevo support and saying it is for transactional e-mail).
4. Create an **SMTP key**. Write down: server (usually `smtp-relay.brevo.com`), port (`587`), login and the key (this is the password).

## 2. Supabase (use Brevo as the mail server)

1. Supabase dashboard > your project > **Authentication > Emails > SMTP Settings** (older dashboards: *Project Settings > Auth > SMTP*).
2. Turn on **Enable custom SMTP** and fill in:
   - Sender email: the sender you verified in Brevo
   - Sender name: `Rulvix`
   - Host: `smtp-relay.brevo.com`, Port: `587`
   - Username: your Brevo SMTP login, Password: your Brevo SMTP key
3. **Authentication > Rate Limits**: raise the e-mail limit (with custom SMTP the default is low, around 30 per hour).
4. **Authentication > Providers > Email**: keep **Email** enabled, **Confirm email** OFF, **Email OTP length** 6 (expiry 3600 seconds is fine).

## 3. Pretty e-mails with the Rulvix logo

Supabase dashboard > **Authentication > Emails > Templates**:

| Template | Subject | Body (paste the whole file) |
| --- | --- | --- |
| **Magic Link** (used for the sign-in / 2FA code) | `{{ .Token }} is your Rulvix verification code` | [email-templates/sign-in-code.html](email-templates/sign-in-code.html) |
| **Reset Password** | `{{ .Token }} is your Rulvix password reset code` | [email-templates/reset-password.html](email-templates/reset-password.html) |

The logo is loaded from `App logo/Rulvix-email-logo.png` through
`https://raw.githubusercontent.com/rippp15k/rulvix/main/App%20logo/Rulvix-email-logo.png`.
That link only works while the repository is **public**. If you keep it private, upload the logo to a public Supabase Storage bucket
(free) and replace the `src` in both templates.

### Making Gmail show "Copy code"

Gmail on Android and iOS shows a **Copy code** button under the subject for verification e-mails. As far as is publicly documented it is
detected automatically (no special markup you can add), so the templates follow what makes detection most likely:

- the code is in the **subject** (`123456 is your Rulvix verification code`, same pattern GitHub uses),
- the body starts with one plain sentence, "Your Rulvix verification code is 123456", as normal text,
- the code appears **once** in the body, as a single token with no spaces or wide letter-spacing, and there is no hidden preheader repeating it.

It is up to Gmail whether the button appears (it may also depend on how well-known the sender domain is), so it can not be promised. After changing a template, paste the new file into Supabase again. Inside the app you can also tap **Paste code**: if you copied
the code, Rulvix reads it from the clipboard and signs you in.

## 4. Test

1. Open Rulvix > sign-in page > **Forgot password** > type your e-mail > **Email me a code**.
2. A mail from "Rulvix" with the logo and a 6-digit code should arrive within a minute. Check spam the first time.
3. Enter the code in the six boxes. After the green check you choose a new password.

## Troubleshooting

| Message in the app | Cause |
| --- | --- |
| "The email could not be sent. Check the SMTP settings..." | Wrong Brevo login/key, sender not verified, or SMTP not activated in Brevo |
| "Too many requests..." | Raise the e-mail rate limit in Supabase |
| "Wrong code" / "That code expired" | Codes work once and for a short time. Tap **Resend code** |
| "No account with that email" | That e-mail has no Rulvix account yet |

## Reset with Google

**Forgot password > Reset with Google** needs no e-mail setup. The Google account picked must have the same e-mail as the Rulvix account.
Google proves who you are, then you choose a new Rulvix password; your Google password is never touched. This needs the Google provider
set up in Supabase (see the Cloud sync section of the README).
