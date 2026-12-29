# Plain Android framework only, no reflection on app classes: the default
# Android rules (and the keep rules aapt makes for views, activities,
# services and receivers) are all this app needs.

# Lists the code R8 found unused, for spotting leftover code.
-printusage build/outputs/r8-unused.txt
