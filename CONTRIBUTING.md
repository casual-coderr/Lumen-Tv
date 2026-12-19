# Contributing

Thanks for helping. A few ground rules keep the project small and consistent.

- **Design:** minimal and Apple-like. Black background, large type, rounded shapes, no clutter. Every
  element should earn its place. Screenshots in pull requests help a lot.
- **Dependencies:** only Media3 and its runtime needs (see `build.gradle`, and `fetch-libs.ps1` for the script build). Anything new needs a reason in the PR.
- **Remote first:** everything must work with a D-pad, OK and Back.
- **Code style:** match the surrounding code. Java 8 source level, minSdk 26.
- **Content:** never add playlists, channel lists or stream URLs to the repository.
- **Testing:** build with `gradlew assembleDebug` and try it on a real Android TV box or an emulator.

Good first issues: number-key entry, search from the phone page, audio and subtitle track picker,
Xtream Codes login, a settings screen for refresh interval.
