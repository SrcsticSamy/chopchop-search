package dev.chopchop.search.search

import android.provider.Settings

/**
 * Static catalog of standard AOSP system settings deep-links mapped to searchable
 * titles, summaries, and extensive keywords/synonyms.
 */
object SystemSettingsCatalog {
    /**
     * Standard AOSP settings catalog entries. Every entry is subsequently validated
     * at runtime via PackageManager.resolveActivity before being presented in search.
     */
    val entries: List<SettingItem> =
        listOf(
            SettingItem(
                id = "settings.system",
                title = "Settings",
                summary = "System settings & configuration",
                intentAction = Settings.ACTION_SETTINGS,
                keywords =
                    listOf(
                        "settings",
                        "system settings",
                        "preferences",
                        "configuration",
                        "system",
                        "options",
                        "android settings",
                    ),
            ),
            SettingItem(
                id = "settings.wifi",
                title = "Wi-Fi",
                summary = "Network & internet",
                intentAction = Settings.ACTION_WIFI_SETTINGS,
                keywords =
                    listOf(
                        "wifi",
                        "wi-fi",
                        "wireless",
                        "internet",
                        "network",
                        "wlan",
                        "ssid",
                        "connection",
                        "router",
                        "broadband",
                    ),
            ),
            SettingItem(
                id = "settings.bluetooth",
                title = "Bluetooth",
                summary = "Connected devices",
                intentAction = Settings.ACTION_BLUETOOTH_SETTINGS,
                keywords =
                    listOf(
                        "bluetooth",
                        "bt",
                        "pair",
                        "wireless",
                        "devices",
                        "headphones",
                        "audio",
                        "earbuds",
                        "controller",
                        "accessories",
                    ),
            ),
            SettingItem(
                id = "settings.hotspot",
                title = "Hotspot & Tethering",
                summary = "Portable hotspot, USB & Bluetooth tethering",
                intentAction = "android.settings.TETHER_SETTINGS",
                keywords =
                    listOf(
                        "hotspot",
                        "tethering",
                        "tether",
                        "portable hotspot",
                        "usb tethering",
                        "personal hotspot",
                        "wifi sharing",
                        "ap",
                        "access point",
                        "share internet",
                    ),
            ),
            SettingItem(
                id = "settings.display",
                title = "Display",
                summary = "Brightness, refresh rate, screen timeout",
                intentAction = Settings.ACTION_DISPLAY_SETTINGS,
                keywords =
                    listOf(
                        "display",
                        "screen",
                        "brightness",
                        "refresh rate",
                        "hz",
                        "resolution",
                        "font size",
                        "screen timeout",
                        "sleep",
                        "hdr",
                        "peak refresh rate",
                    ),
            ),
            SettingItem(
                id = "settings.dark_theme",
                title = "Dark Theme",
                summary = "Display & appearance",
                intentAction = "android.settings.DARK_THEME_SETTINGS",
                keywords =
                    listOf(
                        "dark mode",
                        "dark theme",
                        "night mode",
                        "light mode",
                        "theme",
                        "appearance",
                        "black theme",
                    ),
            ),
            SettingItem(
                id = "settings.sound",
                title = "Sound & Vibration",
                summary = "Volume, ringtone, Do Not Disturb",
                intentAction = Settings.ACTION_SOUND_SETTINGS,
                keywords =
                    listOf(
                        "sound",
                        "audio",
                        "volume",
                        "ringtone",
                        "vibration",
                        "vibrate",
                        "do not disturb",
                        "dnd",
                        "media volume",
                        "silent",
                        "notification sound",
                        "haptics",
                    ),
            ),
            SettingItem(
                id = "settings.battery",
                title = "Battery",
                summary = "Power usage, battery saver",
                intentAction = "android.intent.action.POWER_USAGE_SUMMARY",
                keywords =
                    listOf(
                        "battery",
                        "power",
                        "battery saver",
                        "battery health",
                        "power usage",
                        "charging",
                        "energy",
                        "percentage",
                        "battery usage",
                    ),
            ),
            SettingItem(
                id = "settings.battery_saver",
                title = "Battery Saver",
                summary = "Low power mode, extend battery life",
                intentAction = Settings.ACTION_BATTERY_SAVER_SETTINGS,
                keywords =
                    listOf(
                        "battery saver",
                        "power saver",
                        "low power mode",
                        "battery",
                        "energy saver",
                        "extend battery",
                        "power saving",
                    ),
            ),
            SettingItem(
                id = "settings.storage",
                title = "Storage",
                summary = "Internal shared storage",
                intentAction = Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
                keywords =
                    listOf(
                        "storage",
                        "memory",
                        "space",
                        "disk",
                        "free up space",
                        "clean",
                        "cache",
                        "sd card",
                        "ram",
                    ),
            ),
            SettingItem(
                id = "settings.nfc",
                title = "NFC",
                summary = "Contactless payments & sharing",
                intentAction = Settings.ACTION_NFC_SETTINGS,
                keywords =
                    listOf(
                        "nfc",
                        "contactless",
                        "tap to pay",
                        "google pay",
                        "wallet",
                        "near field communication",
                        "beam",
                    ),
            ),
            SettingItem(
                id = "settings.vpn",
                title = "VPN",
                summary = "Virtual private network, private DNS",
                intentAction = Settings.ACTION_VPN_SETTINGS,
                keywords =
                    listOf(
                        "vpn",
                        "virtual private network",
                        "dns",
                        "private dns",
                        "proxy",
                        "tunnel",
                        "secure connection",
                    ),
            ),
            SettingItem(
                id = "settings.developer",
                title = "Developer Options",
                summary = "USB debugging, bug reports, animation scale",
                intentAction = Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
                keywords =
                    listOf(
                        "developer options",
                        "dev options",
                        "usb debugging",
                        "adb",
                        "developer settings",
                        "build number",
                        "animation scale",
                        "oem unlocking",
                    ),
            ),
            SettingItem(
                id = "settings.accessibility",
                title = "Accessibility",
                summary = "Screen readers, display size, captions",
                intentAction = Settings.ACTION_ACCESSIBILITY_SETTINGS,
                keywords =
                    listOf(
                        "accessibility",
                        "talkback",
                        "screen reader",
                        "captions",
                        "magnification",
                        "hearing aid",
                        "subtitles",
                        "high contrast",
                        "font size",
                    ),
            ),
            SettingItem(
                id = "settings.location",
                title = "Location",
                summary = "GPS, location access, precision",
                intentAction = Settings.ACTION_LOCATION_SOURCE_SETTINGS,
                keywords =
                    listOf(
                        "location",
                        "gps",
                        "positioning",
                        "maps",
                        "geo",
                        "geolocation",
                        "location access",
                    ),
            ),
            SettingItem(
                id = "settings.apps",
                title = "Apps",
                summary = "Manage applications, default apps, permissions",
                intentAction = Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS,
                keywords =
                    listOf(
                        "apps",
                        "manage apps",
                        "applications",
                        "app list",
                        "installed apps",
                        "default apps",
                        "permissions",
                    ),
            ),
            SettingItem(
                id = "settings.security",
                title = "Security",
                summary = "Screen lock, fingerprint, biometrics",
                intentAction = Settings.ACTION_SECURITY_SETTINGS,
                keywords =
                    listOf(
                        "security",
                        "screen lock",
                        "fingerprint",
                        "face unlock",
                        "pin",
                        "password",
                        "biometrics",
                        "pattern",
                        "encryption",
                    ),
            ),
            SettingItem(
                id = "settings.privacy",
                title = "Privacy",
                summary = "Permission manager, camera/mic indicators",
                intentAction = Settings.ACTION_PRIVACY_SETTINGS,
                keywords =
                    listOf(
                        "privacy",
                        "permission manager",
                        "permissions",
                        "camera access",
                        "microphone access",
                        "privacy dashboard",
                    ),
            ),
            SettingItem(
                id = "settings.date_time",
                title = "Date & Time",
                summary = "Automatic time, 24-hour format, time zone",
                intentAction = Settings.ACTION_DATE_SETTINGS,
                keywords =
                    listOf(
                        "date",
                        "time",
                        "clock",
                        "time zone",
                        "24 hour",
                        "automatic time",
                        "calendar",
                    ),
            ),
            SettingItem(
                id = "settings.language",
                title = "Languages",
                summary = "System languages & region",
                intentAction = Settings.ACTION_LOCALE_SETTINGS,
                keywords =
                    listOf(
                        "language",
                        "languages",
                        "locale",
                        "region",
                        "translation",
                    ),
            ),
            SettingItem(
                id = "settings.on_screen_keyboard",
                title = "On-screen Keyboard",
                summary = "Virtual keyboard, Gboard, voice typing",
                intentAction = Settings.ACTION_INPUT_METHOD_SETTINGS,
                keywords =
                    listOf(
                        "keyboard",
                        "on-screen keyboard",
                        "virtual keyboard",
                        "input",
                        "input method",
                        "gboard",
                        "voice typing",
                        "spell check",
                    ),
            ),
            SettingItem(
                id = "settings.physical_keyboard",
                title = "Physical Keyboard",
                summary = "External keyboard layout & shortcuts",
                intentAction = Settings.ACTION_HARD_KEYBOARD_SETTINGS,
                keywords =
                    listOf(
                        "physical keyboard",
                        "hardware keyboard",
                        "keyboard layout",
                        "external keyboard",
                        "keyboard",
                    ),
            ),
            SettingItem(
                id = "settings.default_apps",
                title = "Default Apps",
                summary = "Default browser, home app, phone, SMS",
                intentAction = Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
                keywords =
                    listOf(
                        "default apps",
                        "default browser",
                        "default launcher",
                        "home app",
                        "phone app",
                        "sms app",
                    ),
            ),
            SettingItem(
                id = "settings.data_usage",
                title = "Data Usage",
                summary = "Mobile data, Wi-Fi usage, data saver",
                intentAction = Settings.ACTION_DATA_USAGE_SETTINGS,
                keywords =
                    listOf(
                        "data usage",
                        "mobile data",
                        "cellular data",
                        "data saver",
                        "wifi usage",
                    ),
            ),
            SettingItem(
                id = "settings.airplane",
                title = "Airplane Mode",
                summary = "Turn off cellular, Wi-Fi, and Bluetooth",
                intentAction = Settings.ACTION_AIRPLANE_MODE_SETTINGS,
                keywords =
                    listOf(
                        "airplane mode",
                        "flight mode",
                        "offline",
                        "aeroplane",
                        "turn off cellular",
                    ),
            ),
            SettingItem(
                id = "settings.cast",
                title = "Cast",
                summary = "Screen mirroring, wireless display",
                intentAction = Settings.ACTION_CAST_SETTINGS,
                keywords =
                    listOf(
                        "cast",
                        "screen mirroring",
                        "smart view",
                        "chromecast",
                        "wireless display",
                        "project screen",
                    ),
            ),
            SettingItem(
                id = "settings.notifications",
                title = "Notifications",
                summary = "App notifications, notification history",
                intentAction = "android.settings.NOTIFICATION_SETTINGS",
                keywords =
                    listOf(
                        "notifications",
                        "alerts",
                        "notification history",
                        "status bar",
                        "heads up",
                        "badges",
                    ),
            ),
            SettingItem(
                id = "settings.wallpaper",
                title = "Wallpaper & Style",
                summary = "Wallpaper, accent color, theme, glyph interface",
                intentAction = "android.settings.WALLPAPER_SETTINGS",
                keywords =
                    listOf(
                        "wallpaper",
                        "styles",
                        "theme",
                        "colors",
                        "glyph",
                        "glyph interface",
                        "accent color",
                        "lock screen",
                        "home screen",
                        "nothing os",
                    ),
            ),
            SettingItem(
                id = "settings.about_device",
                title = "About Phone",
                summary = "Status, Android version, model, build number",
                intentAction = Settings.ACTION_DEVICE_INFO_SETTINGS,
                keywords =
                    listOf(
                        "about phone",
                        "about device",
                        "device info",
                        "status",
                        "android version",
                        "model",
                        "build number",
                        "imei",
                        "specs",
                        "hardware",
                    ),
            ),
            SettingItem(
                id = "settings.system_update",
                title = "System Update",
                summary = "Check for Android system updates",
                intentAction = "android.settings.SYSTEM_UPDATE_SETTINGS",
                keywords =
                    listOf(
                        "system update",
                        "software update",
                        "ota",
                        "check for updates",
                        "android update",
                        "firmware",
                        "patch",
                    ),
            ),
            SettingItem(
                id = "settings.network",
                title = "Network & Internet",
                summary = "Mobile network, SIM cards, Private DNS, data saver",
                intentAction = Settings.ACTION_WIRELESS_SETTINGS,
                keywords =
                    listOf(
                        "network",
                        "internet",
                        "dns",
                        "private dns",
                        "cellular",
                        "mobile data",
                        "sim",
                        "roaming",
                        "data saver",
                    ),
            ),
            SettingItem(
                id = "settings.night_light",
                title = "Night Light",
                summary = "Amber screen tint for reading in low light",
                intentAction = "android.settings.NIGHT_DISPLAY_SETTINGS",
                keywords =
                    listOf(
                        "night light",
                        "blue light",
                        "reading mode",
                        "eye comfort",
                        "amber",
                        "night display",
                    ),
            ),
        )
}
