<p align="center"><img src="docs/logo.png" width="128" alt="SpendBit logo: a smiling wallet with a rupee coin"></p>

# SpendBit

An Android expense tracker for India that notices your payments by itself. Pay with GPay, PhonePe, Paytm, a card or cash from an
ATM, and a card pops up asking what it was for. Set monthly budgets and get a warning before you overspend.

Everything stays on your phone. The app does not ask for internet access.

| Pop-up after paying | Home | Insights | Budgets |
|---|---|---|---|
| ![Pop-up card](docs/popup.png) | ![Home screen](docs/home.png) | ![Insights screen](docs/insights.png) | ![Budgets screen](docs/budgets.png) |

*Sample data.*

## What you can use it for

- **Know where the money goes.** You pay ₹250 at a restaurant, the card pops up, you tap Food, done. No typing.
- **Keep a limit.** Set ₹2,000 a month for food. SpendBit alerts you at 70%, 80% and 100%.
- **Look back.** See spending by category, day, shop and month, and where this month is heading.
- **Start with history.** Import the last 3 months from the bank SMS already on your phone.
- **Avoid double counting.** Mark card bills and moves between your own accounts as Self transfer, and they stay out of the totals.
- **Track cash.** Add it by hand, or from the Quick Settings tile.
- **Take your data with you.** Export to Excel (CSV), or back up and restore everything.

## Set it up on your phone

You need Android 8 or newer.

### 1. Install

1. On your phone, [download SpendBit-1.4.apk](https://github.com/prince-1104/spendbit/raw/main/download/SpendBit-1.4.apk). You can also [build it yourself](#build-it-yourself).
2. Open the file. If Android asks, allow your browser or file manager to install apps.
3. If Google Play Protect blocks it, that is because the app reads SMS and does not come from the Play Store. Installing from a
   computer usually works instead: turn on USB debugging on the phone, connect it, and run `adb install SpendBit-1.4.apk`.

### 2. Allow access

Open SpendBit, tap **Set up**, and allow these:

| Access | Why |
|---|---|
| SMS | Reads bank messages about payments |
| Payment app notifications | Reads alerts from payment apps, bank apps, and bank emails in Gmail |
| Alerts | Asks for a category and warns about budgets |
| Pop-up card | Shows the card over the app you paid with |
| Run in background | Stops the phone from closing SpendBit |

**A switch is greyed out?** Open App info for SpendBit, tap ⋮ at the top right, and choose **Allow restricted settings**.

**Only a notification, no pop-up?** Check that **Pop-up card** is allowed in Settings, then tap **Test the pop-up card** and open
another app: the card comes after 5 seconds. Some payment apps hide pop-ups while they are open, and then the card shows when you
leave them. If the phone was locked, it shows after you unlock. Tapping the notification always opens the same card.

### 3. Make it yours

1. Tap **Import last 3 months** to bring in past payments.
2. In **Budgets**, tap a category to set its monthly limit.
3. In **Settings > Front categories**, choose the four you use most.
4. Turn on email alerts at your bank, and Gmail notifications. Some banks, such as HDFC and ICICI,
   [stop SMS for small payments in January 2027](https://www.businesstoday.in/personal-finance/banking/story/hdfc-bank-icici-bank-canara-bank-sms-alert-rules-to-change-from-january-2027-what-customers-need-to-know-572821-2026-12-14),
   but keep sending emails.

## Privacy

- There is no internet permission, no account, no ads and no analytics.
- SMS from ordinary phone numbers are skipped. Business messages are checked on the phone, and only the ones that look like payments are kept.
- Only notifications from [a fixed list of apps](app/src/main/kotlin/com/expnso/app/capture/PaymentNotificationListener.kt) are read.
- Uninstalling deletes everything, so save a backup first. Backup files are not encrypted.

## What it cannot do

- It cannot read your GPay or PhonePe history directly. It relies on SMS and notifications, so a payment with neither is missed.
- Message formats differ between banks, and some will not be recognised yet. Payments in foreign currency are not detected.

## Build it yourself

You need JDK 17 or newer and the Android SDK (platform 36). Android Studio sets up both.

    ./gradlew test                  # all tests; screen pictures land in app/build/screens
    ./gradlew :app:assembleDebug    # app/build/outputs/apk/debug/app-debug.apk

For a release build, create `keystore.properties` in the project root with `storeFile` (relative to `app/`), `storePassword`, `keyAlias`
and `keyPassword`, then run `./gradlew :app:assembleRelease`. Keep the key: an update installs over the app only when it has the same signature.
Never commit either file.

## How the code is laid out

- `core`: plain Kotlin, no Android. `PaymentParser` reads messages, `Dedupe` spots one payment reported by several sources, `Budgets`
  holds the alert levels, `Merchants` the default categories and guesses, `Analytics` the sums behind the charts.
- `app/data`: Room database, settings, backup. `app/capture`: SMS receiver, notification listener, alerts. `app/popup`: the pop-up card.
  `app/ui`: Compose screens.

The app was first called Expnso. The package and app id (`com.expnso.app`) keep that name on purpose, because a different id would be a
separate app without the data people already have.

## Contributing

The most useful help is a bank message that SpendBit missed. Please **remove names, account numbers and references** before sharing one.

- **New message format:** add the text to `PaymentParserTest`, then adjust `PaymentParser`.
- **Another payment app:** add its package name to `PaymentNotificationListener.APPS`.
- **Other alert percentages:** change `Budgets.ALERT_LEVELS`.
- **Database columns:** raise `version` in `ExpnsoDb` and add a Room migration, or existing data is lost.

## Licence

[GPL-3.0](LICENSE). You may use, change and share it, and changed versions you share must be open source too.
