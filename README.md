# Glass Mail

A home-screen widget that shows your Gmail inbox on a see-through, tintable "glass" panel.

## What it does
- Reads your inbox over IMAP (`imap.gmail.com`) using a Google **app password**; no Google Cloud setup.
- Shows Primary, Social, Promotions, Updates, the whole inbox, Unread or Starred mail.
- Each row: sender ("me" for your own), date/time, subject, a line of preview text, paperclip for attachments; unread is bold.
- Glass look settings with a live preview: panel tint and opacity, email-card tint and opacity, corner roundness, glass sheen, edge highlight, text colour and size.
- Tap an email or the title to open Gmail, the pencil to compose, the circular arrow to refresh, the envelope icon for these settings.

## Setting up
1. Turn on 2-Step Verification for your Google account.
2. Create an app password at https://myaccount.google.com/apppasswords.
3. Open Glass Mail, type your Gmail address and paste the app password, tap **Save and test sign-in**.
4. Long-press the home screen, add the **Glass Mail** widget.

## Privacy
The app password is encrypted with an Android Keystore key and never leaves the phone. Emails are cached in the app's private storage. The app connects only to Gmail. Backup is disabled.

## Notes
- Android widgets cannot blur what is behind them; the glass is a tinted translucent panel with a sheen and edge light.
- Rows open the Gmail app, not the individual message (IMAP has no way to link to one).
- Refresh interval is 15 minutes to 4 hours; Android chooses the exact moment to save battery.
- Built by GitHub Actions (`.github/workflows`), signed with the fixed key `app/glassmail.keystore` so updates install over the old version. Keep the repository private.
