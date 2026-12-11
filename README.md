# ColorStudio

A Swing desktop app for analysing and optimising a painter's palette: a colour
wheel of the supply paints, custom palettes and their gamut, mixing and
optimal-mix search, sessions, and image tools (sampling, value studies, line
sketches, colour clusters). Originally incubated in the Scratchpad project.

## Build and run

    mvn clean package                  # runs the tests, builds target/ColorStudio-1.0-bin.{tar.gz,zip}
    mvn -Dmaven.test.skip=true package # skip the tests

The distribution unpacks to `ColorStudio-1.0/` with a `colorstudio` launcher
script and a `lib/` folder. Requires Java 17+.

Local install: `cs-deploy-app` builds and installs into
`~/softwares/bin/ColorStudio-1.0` (previous install kept as `.bak`); `cs`
launches it.

Design notes and progress: `docs/milestones.md`.
