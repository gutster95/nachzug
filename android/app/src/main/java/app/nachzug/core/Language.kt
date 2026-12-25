package app.nachzug.core

import java.util.Locale

/** German on German devices, English otherwise. Also follows the per-app language in the Android settings. */
val german: Boolean get() = Locale.getDefault().language == "de"

val numbers: Locale get() = if (german) Locale.GERMANY else Locale.US

/** Every visible text is written in both languages side by side. */
fun t(de: String, en: String) = if (german) de else en
