# Publishing TLRecord on Samsung Galaxy Store

Galaxy Store has no sign-up or yearly fee. Samsung only takes a share when someone buys Pro. Allow a few days in total: Samsung reviews your seller status and then the app.

You'll need a Samsung account, about 30 minutes for the forms, and (for selling Pro) bank or PayPal details so Samsung can pay you.

## 1. Add the signing key to GitHub (5 min)

Every Galaxy Store update must be signed with the same key. Open `TLRecord signing key - GitHub secrets.txt` (sent to you separately) and add the four secrets it lists:

**GitHub → TLRecord repo → Settings → Secrets and variables → Actions → New repository secret**

Then re-run the latest **Android** workflow (Actions tab → Android → Re-run all jobs). Its `TLRecord-apk` artifact now contains `TLRecord-galaxy-store.apk`, signed with your key. That's the file you upload to Samsung.

Keep the key file somewhere safe. If it's lost, the app can't be updated on Galaxy Store.

## 2. Create your seller account (10 min, then Samsung reviews)

1. Go to [seller.samsungapps.com](https://seller.samsungapps.com) and choose **Sign up**. Sign in with your Samsung account (or create one).
2. Fill in your seller details. Choose **Individual** if you're not a company.
3. Request **Commercial Seller** status. You need it to publish at all, and to sell Pro. Add your bank or PayPal details when asked.
4. Wait for Samsung to approve it (usually a few working days).

## 3. Add the app (20 min)

In Seller Portal: **Add New Application → Android**, default language **English (UK)**.

**Binary tab**
- Upload `TLRecord-galaxy-store.apk` from step 1.

**App Information tab**
- **App title**: `TLRecord - LIVE Recorder`
- **Description**: copy from [store/galaxy/description.txt](../store/galaxy/description.txt)
- **Icon**: [store/galaxy/icon-512.png](../store/galaxy/icon-512.png)
- **Screenshots**: everything in [store/galaxy/screenshots](../store/galaxy/screenshots)
- **Category**: Video Players & Editors (or Multimedia)
- **Age rating**: answer the questionnaire honestly. The app shows video from another platform, so choose a teen/16+ rating rather than "everyone".
- **Privacy policy URL**: `https://github.com/RJ22256/TLRecord/blob/main/docs/privacy-policy.md`. This link works once the `android-app` branch is merged into `main`.
- **Support email**: your email address.

**Country/Region & Price tab**
- **Free**, in the countries you want.

**In-App Purchase tab** (sell Pro)
1. **Add New Item**
2. **Item ID**: `tlrecord_pro`. It must be exactly this; the app looks for it.
3. **Type**: Item, non-consumable (bought once, kept forever)
4. **Title**: `TLRecord Pro`. **Description**: `Record several LIVEs at the same time. One payment.`
5. Set the price (for example £3.99), save, and make sure the item is **Active**.

**Review Information tab**
- Explain how to test: "Add any public creator who is currently LIVE (for example a 24/7 news channel) on the Watching tab. TLRecord records the stream automatically. Pro is the in-app item `tlrecord_pro`, which unlocks recording more than one LIVE at once."

Then **Submit**.

## 4. Test Pro before launch (optional)

In Seller Portal, add your Samsung account under **Profile → License Test**. Debug builds of the Galaxy flavor use Samsung's test mode, so licence testers can "buy" Pro without being charged.

## 5. Publish the free GitHub download too

Tag a release and GitHub Actions attaches `TLRecord.apk` to it:

**GitHub → Releases → Draft a new release → tag `v1.0.0` → Publish**

That APK has the same free limit; its Pro button opens TLRecord's Galaxy Store page.

## Things that can get an app rejected, and what's already handled

- **Third-party brand names.** The title and icon don't use "TikTok". The description mentions the platform once, with a clear "not affiliated" line. If Samsung objects, remove that mention.
- **Background work.** TLRecord shows a notification whenever it watches or records, and doesn't keep the phone awake between checks.
- **Copyright.** The app and description tell users to keep recordings for personal viewing. Reviewers sometimes reject apps that save content from other platforms; if that happens, reply through Seller Portal pointing to the public-content-only design and the personal-use notice.

## Updating later

Push changes, let the workflow build, then upload the new `TLRecord-galaxy-store.apk` under **Binary** for a new version. The version code goes up automatically with each CI run.
