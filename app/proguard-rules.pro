# WorkBox keeps no model classes that R8 could strip by reflection, so the default
# Android rules are enough. Add targeted keeps here if a library ever needs one.

# Keep line numbers in release crashes readable.
-keepattributes SourceFile,LineNumberTable
