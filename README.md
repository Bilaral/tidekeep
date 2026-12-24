# Tidekeep

A personal tracker where every task is a fish or a coral. It works with no internet and syncs when it reconnects.

- `www/` is the app. It opens in a browser and can be installed on a computer.
- `android/` is the Android app, with a Home screen widget and reminders.
- `firestore.rules` keeps each person's synced data private to them.

Every change to `main` updates the website and builds a new Android app. No personal data is stored in this repository.
