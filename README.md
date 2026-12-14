# Chirp
# 🐦 Chirp

### A Twitter-inspired social networking app built for Android.

Chirp is a lightweight social networking application inspired by Twitter (now X). It brings the classic social media experience to Android devices, with a focus on simplicity, lightweight performance and compatibility with older phones.

Chirp allows users to create accounts, share their thoughts, interact with other users, follow people and build their own profiles. The goal is to create a simple social platform that provides the essential features of a modern social network without requiring powerful hardware or a recent Android version.

Unlike many modern social media applications, Chirp is specifically designed with older Android devices in mind. It aims to bring social networking back to devices that are no longer supported by most modern applications.

**Chirp has been successfully tested on the Vodafone Smart 2, with all currently implemented features working.**

---

## Current Features

The following features are already implemented and tested.

### Accounts and Authentication
- [x] Create a new account
- [x] Log in using a username
- [x] Log in using an email address
- [x] Password-based authentication
- [x] Save login sessions
- [x] Automatic session refreshing
- [x] Log out of your account

### Posts and Timeline
- [x] Create and publish posts
- [x] View the latest posts
- [x] Refresh the timeline
- [x] Display usernames and timestamps
- [x] Display like and reply counts
- [x] Delete your own posts
- [x] Support posts up to 1000 characters

### Social Interactions
- [x] Like posts
- [x] Unlike posts
- [x] Reply to posts
- [x] View replies
- [x] Display reply counts
- [x] Display like counts

### Profiles and Following
- [x] View user profiles
- [x] Edit your display name
- [x] Edit your profile biography
- [x] Follow other users
- [x] Unfollow users
- [x] View follower counts
- [x] View following counts
- [x] View the number of posts published by a user
- [x] View posts from individual profiles
- [x] See whether you already follow someone

### Appearance
- [x] Purple-blue theme (v0.6)

---

## Next Update – Planned Features

The next update will focus on expanding account customization and adding more essential social networking features.

### More Account Customization
- [ ] Profile pictures
- [ ] More profile customization options
- [ ] Improved profile editing
- [ ] Additional account settings
- [ ] More control over personal account information

### Account Improvements
- [ ] Improved account management
- [ ] More account preferences
- [ ] Better login and registration experience
- [ ] Improved password and account settings

### More Basic Social Features
- [ ] Search for other users
- [ ] Small picture uploads in posts
- [ ] Guest posting without an account (IRC-style)
- [ ] Improved user discovery
- [ ] More timeline options
- [ ] Better post interactions
- [ ] Additional social networking functionality

### General Improvements
- [x] Improved user interface — purple-blue theme
- [ ] Better navigation
- [ ] Improved error messages
- [ ] Performance optimizations
- [ ] General bug fixes

*Features listed above are planned and are not yet available in the current version, except the purple-blue theme added in v0.6. See `ROADMAP.md` for which features need Supabase server changes.*

---

##  Device Compatibility

Chirp is designed to support older Android devices.

### Successfully tested devices

| Device | Status |
|---|---|
| Vodafone Smart 2 | Tested successfully |

All currently implemented features have been tested on the Vodafone Smart 2, including account registration, login, posting, likes, replies, profiles and following.

### Android Requirements

- Minimum Android version: Android 2.2 (Froyo)
- Minimum SDK: API 8
- Target SDK: API 10

Compatibility with additional devices is still being explored.

---

## Technology and Development

Chirp is developed using lightweight Android technologies.

| Technology | Purpose |
|---|---|
| Java | Application development |
| Android SDK | Android platform |
| Supabase | Backend services |
| Supabase REST API | Database communication |
| Bouncy Castle | TLS networking |
| AAPT2 | Android packaging |
| D8 | DEX compilation |

### Backend

Chirp uses Supabase to handle authentication and social networking data.

The application communicates with its backend to manage accounts, posts, likes, replies, profiles and following relationships.

### Application Architecture

Chirp currently uses a lightweight Java-based Android application structure, with its screens and interface built programmatically rather than relying on large UI frameworks.

---

##  Development Status

Chirp is currently under active development.

The current version already includes the essential foundations of a Twitter-style social networking application. Account creation, authentication, posting, likes, replies, profiles and following have all been tested successfully on real hardware.

The next development stage will focus on expanding account customization, introducing additional basic social features and improving the overall user experience.

**Security notice:** The current TLS implementation is still marked as test-only and does not verify server certificates. Proper certificate verification is an important planned improvement. Avoid using passwords that you use for other accounts until this is fixed.

---

## 🗺️ Project Roadmap

| Version | Focus |
|---|---|
| 0.5 | Core social networking features |
| 0.6 | Account customization and additional basic features |
| Future releases | More social features, improvements and refinements |

---

Made with help of claude a little and in the future update my friend will make the logo and icon XD
