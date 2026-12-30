# Openchat

A black-and-white Android chat app (Kotlin, Jetpack Compose, Firebase).

## 1. Create the free backend (about 10 minutes, once)

The app needs a server so different phones can talk. Firebase's free Spark plan is enough to start.

1. Go to https://console.firebase.google.com and create a project.
2. Add an **Android app** with the package name `com.openchat.app`.
3. Download `google-services.json` and put it in the `app/` folder.
4. **Authentication > Sign-in method**: enable **Email/Password**. (Users only ever see username and password.)
5. **Firestore Database**: create a database in production mode, in a region near your users.
6. Open the **Rules** tab, replace everything with the contents of `firestore.rules`, and press **Publish**.

## 2. Build the app

**Option A: Android Studio.** Open this folder, wait for the sync, plug in your phone, press Run.

**Option B: no software to install.** Create a private GitHub repository, upload everything in this folder
(including the hidden `.github` folder and your `google-services.json`), then open the **Actions** tab.
When "Build APK" finishes, download `Openchat-apk`, unzip it, and open the APK on your phone
(Android will ask you to allow installing from that source).

## 3. Try it

Create two accounts (two phones, or log out and back in) and:

- [ ] Sign up, then change the profile picture
- [ ] Create a public chatroom; join it from the second account under Explore
- [ ] Create a group chat; invite the second account from the chat's (i) screen; accept under Invites
- [ ] Send a direct message with the pencil icon in Inbox
- [ ] Long-press a message: react, reply, edit, delete, report, block
- [ ] Remove a member (as owner) and leave a chat

## Good to know

- **No push notifications.** Messages arrive live while the app is open. Push needs a server function,
  which requires Firebase's paid Blaze plan.
- **No password reset**, because accounts have no email.
- **Pictures are compressed** and stored in the database, because Firebase file storage needs the paid plan.
- **Free plan limits** are daily read/write quotas. Fine for friends; watch usage in the console if it grows.
- **Reports** appear in the `reports` collection in the Firebase console.
- Before a Play Store release you would also need account deletion, a privacy policy, signing, and newer
  library versions.
