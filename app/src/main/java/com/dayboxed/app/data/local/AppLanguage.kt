package com.dayboxed.app.data.local

data class AppLanguage(
    val tag: String,
    val nativeName: String
)

object AppLanguages {
    val supported = listOf(
        AppLanguage("en", "English"),
        AppLanguage("as-IN", "অসমীয়া"),
        AppLanguage("bn-IN", "বাংলা"),
        AppLanguage("brx-IN", "बड़ो"),
        AppLanguage("doi-IN", "डोगरी"),
        AppLanguage("gu-IN", "ગુજરાતી"),
        AppLanguage("hi-IN", "हिन्दी"),
        AppLanguage("kn-IN", "ಕನ್ನಡ"),
        AppLanguage("ks-Arab-IN", "کٲشُر"),
        AppLanguage("kok-IN", "कोंकणी"),
        AppLanguage("mai-IN", "मैथिली"),
        AppLanguage("ml-IN", "മലയാളം"),
        AppLanguage("mni-Mtei-IN", "ꯃꯤꯇꯩꯂꯣꯟ"),
        AppLanguage("mr-IN", "मराठी"),
        AppLanguage("ne-IN", "नेपाली"),
        AppLanguage("or-IN", "ଓଡ଼ିଆ"),
        AppLanguage("pa-IN", "ਪੰਜਾਬੀ"),
        AppLanguage("sa-IN", "संस्कृतम्"),
        AppLanguage("sat-IN", "ᱥᱟᱱᱛᱟᱲᱤ"),
        AppLanguage("sd-Arab-IN", "سنڌي"),
        AppLanguage("ta-IN", "தமிழ்"),
        AppLanguage("te-IN", "తెలుగు"),
        AppLanguage("ur-IN", "اردو")
    )
}
