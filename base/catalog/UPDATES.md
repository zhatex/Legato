# Metadata scripts

Legato ships its metadata scripts (`deezer.js`, `tidal.js`, `ytmusic.js`, `prelude.js`) bundled in the
app's resources (`src/main/resources/app/myspoti/catalog/metadata/`) and always uses those copies.
Remote script fetching is disabled: on start any previously downloaded set and update schedule are
dropped, and `catalog.update` reports that remote script updates are disabled.

The signing, verification, store and updater classes remain in this module for the unit tests and
for anyone who later decides to publish signed sets from a repository they control. Any such updater
requires an explicit base URL; there is no built-in publishing address in the app.
