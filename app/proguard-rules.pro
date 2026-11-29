# R8 rules for release (安卓开发规范 §10: precise keeps only, no package-wide -keep).
#
# Nothing app-specific is needed today — every reflective entry point is covered by the
# consumer rules its library ships inside the AAR/JAR:
#   - Compose runtime/ui                → androidx.compose.* consumer-rules
#   - SearchViewModel no-arg ctor       → lifecycle-viewmodel (keeps ViewModel <init>())
#   - @Serializable ContactJsonParser DTOs → kotlinx-serialization-core (keeps $serializer/Companion)
#   - PhoneDatabase_Impl / DAO impls       → room-runtime
#   - libphonenumber metadata           → Java resources, not touched by R8
#
# Add a rule here only alongside a reproduced release-only crash, scoped to the exact class.
