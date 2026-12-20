# ShuddhaType release rules.
#
# The libraries used here (Kotlin serialization, DataStore, Compose, AndroidX) ship their own
# shrinker rules, and the keyboard service and activities are kept because the manifest names them.
# Nothing in the app is looked up by reflection, so no further keep rules are needed.

# Readable crash reports in Play Console (upload the mapping file with each release).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
