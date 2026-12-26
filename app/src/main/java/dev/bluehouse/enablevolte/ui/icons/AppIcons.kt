package dev.bluehouse.enablevolte.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The app's icon set: Lucide line icons (v0.468, ISC license, docs/licenses/Lucide-ISC.txt), the same
 * family the Pixel IMS 5G guide uses. Generated from lucide-react; names follow the Material icons they replace.
 */
@Suppress("ktlint:standard:property-naming")
object AppIcons {
    private fun lucide(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach {
                addPath(
                    pathData = addPathNodes(it),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    /** Lucide "settings". */
    val Settings: ImageVector by lazy {
        lucide(
            "settings",
            "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z",
            "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
        )
    }

    /** Lucide "signal-high". */
    val SignalCellularAlt: ImageVector by lazy {
        lucide(
            "signal-high",
            "M2 20h.01",
            "M7 20v-4",
            "M12 20v-8",
            "M17 20V8",
        )
    }

    /** Lucide "refresh-cw". */
    val Refresh: ImageVector by lazy {
        lucide(
            "refresh-cw",
            "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8",
            "M21 3v5h-5",
            "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16",
            "M8 16H3v5",
        )
    }

    /** Lucide "x". */
    val Close: ImageVector by lazy {
        lucide(
            "x",
            "M18 6 6 18",
            "m6 6 12 12",
        )
    }

    /** Lucide "check". */
    val Check: ImageVector by lazy {
        lucide(
            "check",
            "M20 6 9 17l-5-5",
        )
    }

    /** Lucide "sliders-horizontal". */
    val Tune: ImageVector by lazy {
        lucide(
            "sliders-horizontal",
            "M21 4L14 4",
            "M10 4L3 4",
            "M21 12L12 12",
            "M8 12L3 12",
            "M21 20L16 20",
            "M12 20L3 20",
            "M14 2L14 6",
            "M8 10L8 14",
            "M16 18L16 22",
        )
    }

    /** Lucide "activity". */
    val Insights: ImageVector by lazy {
        lucide(
            "activity",
            "M22 12h-2.48a2 2 0 0 0-1.93 1.46l-2.35 8.36a.25.25 0 0 1-.48 0L9.24 2.18a.25.25 0 0 0-.48 0l-2.35 8.36A2 2 0 0 1 4.49 12H2",
        )
    }

    /** Lucide "cpu". */
    val Memory: ImageVector by lazy {
        lucide(
            "cpu",
            "M6 4h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2Z",
            "M10 9h4a1 1 0 0 1 1 1v4a1 1 0 0 1 -1 1h-4a1 1 0 0 1 -1 -1v-4a1 1 0 0 1 1 -1Z",
            "M15 2v2",
            "M15 20v2",
            "M2 15h2",
            "M2 9h2",
            "M20 15h2",
            "M20 9h2",
            "M9 2v2",
            "M9 20v2",
        )
    }

    /** Lucide "info". */
    val Info: ImageVector by lazy {
        lucide(
            "info",
            "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0",
            "M12 16v-4",
            "M12 8h.01",
        )
    }

    /** Lucide "circle-check". */
    val CheckCircle: ImageVector by lazy {
        lucide(
            "circle-check",
            "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0",
            "m9 12 2 2 4-4",
        )
    }

    /** Lucide "sparkles". */
    val AutoAwesome: ImageVector by lazy {
        lucide(
            "sparkles",
            "M9.937 15.5A2 2 0 0 0 8.5 14.063l-6.135-1.582a.5.5 0 0 1 0-.962L8.5 9.936A2 2 0 0 0 9.937 8.5l1.582-6.135a.5.5 0 0 1 .963 0L14.063 8.5A2 2 0 0 0 15.5 9.937l6.135 1.581a.5.5 0 0 1 0 .964L15.5 14.063a2 2 0 0 0-1.437 1.437l-1.582 6.135a.5.5 0 0 1-.963 0z",
            "M20 3v4",
            "M22 5h-4",
            "M4 17v2",
            "M5 18H3",
        )
    }

    /** Lucide "database". */
    val Storage: ImageVector by lazy {
        lucide(
            "database",
            "M3 5a9 3 0 1 0 18 0a9 3 0 1 0 -18 0",
            "M3 5V19A9 3 0 0 0 21 19V5",
            "M3 12A9 3 0 0 0 21 12",
        )
    }

    /** Lucide "wand-sparkles". */
    val SettingsSuggest: ImageVector by lazy {
        lucide(
            "wand-sparkles",
            "m21.64 3.64-1.28-1.28a1.21 1.21 0 0 0-1.72 0L2.36 18.64a1.21 1.21 0 0 0 0 1.72l1.28 1.28a1.2 1.2 0 0 0 1.72 0L21.64 5.36a1.2 1.2 0 0 0 0-1.72",
            "m14 7 3 3",
            "M5 6v4",
            "M19 14v4",
            "M10 2v2",
            "M7 8H3",
            "M21 16h-4",
            "M11 3H9",
        )
    }

    /** Lucide "flask-conical". */
    val Science: ImageVector by lazy {
        lucide(
            "flask-conical",
            "M14 2v6a2 2 0 0 0 .245.96l5.51 10.08A2 2 0 0 1 18 22H6a2 2 0 0 1-1.755-2.96l5.51-10.08A2 2 0 0 0 10 8V2",
            "M6.453 15h11.094",
            "M8.5 2h7",
        )
    }

    /** Lucide "power". */
    val PowerSettingsNew: ImageVector by lazy {
        lucide(
            "power",
            "M12 2v10",
            "M18.4 6.6a9 9 0 1 1-12.77.04",
        )
    }

    /** Lucide "house". */
    val Home: ImageVector by lazy {
        lucide(
            "house",
            "M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8",
            "M3 10a2 2 0 0 1 .709-1.528l7-5.999a2 2 0 0 1 2.582 0l7 5.999A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z",
        )
    }

    /** Lucide "history". */
    val History: ImageVector by lazy {
        lucide(
            "history",
            "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
            "M3 3v5h5",
            "M12 7v5l4 2",
        )
    }

    /** Lucide "heart". */
    val Favorite: ImageVector by lazy {
        lucide(
            "heart",
            "M19 14c1.49-1.46 3-3.21 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.76 0-3 .5-4.5 2-1.5-1.5-2.74-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4.05 3 5.5l7 7Z",
        )
    }

    /** Lucide "radio-tower". */
    val CellTower: ImageVector by lazy {
        lucide(
            "radio-tower",
            "M4.9 16.1C1 12.2 1 5.8 4.9 1.9",
            "M7.8 4.7a6.14 6.14 0 0 0-.8 7.5",
            "M10 9a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M16.2 4.8c2 2 2.26 5.11.8 7.47",
            "M19.1 1.9a9.96 9.96 0 0 1 0 14.1",
            "M9.5 18h5",
            "m8 22 4-11 4 11",
        )
    }

    /** Lucide "zap". */
    val Bolt: ImageVector by lazy {
        lucide(
            "zap",
            "M4 14a1 1 0 0 1-.78-1.63l9.9-10.2a.5.5 0 0 1 .86.46l-1.92 6.02A1 1 0 0 0 13 10h7a1 1 0 0 1 .78 1.63l-9.9 10.2a.5.5 0 0 1-.86-.46l1.92-6.02A1 1 0 0 0 11 14z",
        )
    }

    /** Lucide "chart-column". */
    val Analytics: ImageVector by lazy {
        lucide(
            "chart-column",
            "M3 3v16a2 2 0 0 0 2 2h16",
            "M18 17V9",
            "M13 17V5",
            "M8 17v-3",
        )
    }

    /** Lucide "wifi-off". */
    val WifiOff: ImageVector by lazy {
        lucide(
            "wifi-off",
            "M12 20h.01",
            "M8.5 16.429a5 5 0 0 1 7 0",
            "M5 12.859a10 10 0 0 1 5.17-2.69",
            "M19 12.859a10 10 0 0 0-2.007-1.523",
            "M2 8.82a15 15 0 0 1 4.177-2.643",
            "M22 8.82a15 15 0 0 0-11.288-3.764",
            "m2 2 20 20",
        )
    }

    /** Lucide "wifi". */
    val Wifi: ImageVector by lazy {
        lucide(
            "wifi",
            "M12 20h.01",
            "M2 8.82a15 15 0 0 1 20 0",
            "M5 12.859a10 10 0 0 1 14 0",
            "M8.5 16.429a5 5 0 0 1 7 0",
        )
    }

    /** Lucide "gauge". */
    val Speed: ImageVector by lazy {
        lucide(
            "gauge",
            "m12 14 4-4",
            "M3.34 19a10 10 0 1 1 17.32 0",
        )
    }

    /** Lucide "share-2". */
    val Share: ImageVector by lazy {
        lucide(
            "share-2",
            "M15 5a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
            "M3 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
            "M15 19a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
            "M8.59 13.51L15.42 17.49",
            "M15.41 6.51L8.59 10.49",
        )
    }

    /** Lucide "smartphone". */
    val PhoneAndroid: ImageVector by lazy {
        lucide(
            "smartphone",
            "M7 2h10a2 2 0 0 1 2 2v16a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-16a2 2 0 0 1 2 -2Z",
            "M12 18h.01",
        )
    }

    /** Lucide "book-open". */
    val MenuBook: ImageVector by lazy {
        lucide(
            "book-open",
            "M12 7v14",
            "M3 18a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h5a4 4 0 0 1 4 4 4 4 0 0 1 4-4h5a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1h-6a3 3 0 0 0-3 3 3 3 0 0 0-3-3z",
        )
    }

    /** Lucide "pencil". */
    val Edit: ImageVector by lazy {
        lucide(
            "pencil",
            "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z",
            "m15 5 4 4",
        )
    }

    /** Lucide "trash-2". */
    val Delete: ImageVector by lazy {
        lucide(
            "trash-2",
            "M3 6h18",
            "M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6",
            "M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2",
            "M10 11L10 17",
            "M14 11L14 17",
        )
    }

    /** Lucide "x". */
    val Clear: ImageVector by lazy {
        lucide(
            "x",
            "M18 6 6 18",
            "m6 6 12 12",
        )
    }

    /** Lucide "wrench". */
    val Build: ImageVector by lazy {
        lucide(
            "wrench",
            "M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z",
        )
    }

    /** Lucide "shield-check". */
    val AdminPanelSettings: ImageVector by lazy {
        lucide(
            "shield-check",
            "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z",
            "m9 12 2 2 4-4",
        )
    }

    /** Lucide "plus". */
    val Add: ImageVector by lazy {
        lucide(
            "plus",
            "M5 12h14",
            "M12 5v14",
        )
    }

    /** Lucide "chevron-right". */
    val KeyboardArrowRight: ImageVector by lazy {
        lucide(
            "chevron-right",
            "m9 18 6-6-6-6",
        )
    }

    /** Lucide "arrow-left". */
    val ArrowBack: ImageVector by lazy {
        lucide(
            "arrow-left",
            "m12 19-7-7 7-7",
            "M19 12H5",
        )
    }

    /** Lucide "github". */
    val Github: ImageVector by lazy {
        lucide(
            "github",
            "M15 22v-4a4.8 4.8 0 0 0-1-3.5c3 0 6-2 6-5.5.08-1.25-.27-2.48-1-3.5.28-1.15.28-2.35 0-3.5 0 0-1 0-3 1.5-2.64-.5-5.36-.5-8 0C6 2 5 2 5 2c-.3 1.15-.3 2.35 0 3.5A5.403 5.403 0 0 0 4 9c0 3.5 3 5.5 6 5.5-.39.49-.68 1.05-.85 1.65-.17.6-.22 1.23-.15 1.85v4",
            "M9 18c-4.51 2-5-2-7-2",
        )
    }

    /** WhatsApp logo from Simple Icons (CC0); Lucide has no WhatsApp icon. Filled, not a line icon. */
    val WhatsApp: ImageVector by lazy {
        ImageVector.Builder("whatsapp", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(
                pathData = addPathNodes(
                    "M17.472 14.382c-.297-.149-1.758-.867-2.03-.967-.273-.099-.471-.148-.67.15-.197.297-.767.966-.94 1.164-.173.199-.347.223-.644.075-.297-.15-1.255-.463-2.39-1.475-.883-.788-1.48-1.761-1.653-2.059-.173-.297-.018-.458.13-.606.134-.133.298-.347.446-.52.149-.174.198-.298.298-.497.099-.198.05-.371-.025-.52-.075-.149-.669-1.612-.916-2.207-.242-.579-.487-.5-.669-.51-.173-.008-.371-.01-.57-.01-.198 0-.52.074-.792.372-.272.297-1.04 1.016-1.04 2.479 0 1.462 1.065 2.875 1.213 3.074.149.198 2.096 3.2 5.077 4.487.709.306 1.262.489 1.694.625.712.227 1.36.195 1.871.118.571-.085 1.758-.719 2.006-1.413.248-.694.248-1.289.173-1.413-.074-.124-.272-.198-.57-.347m-5.421 7.403h-.004a9.87 9.87 0 0 1 -5.031 -1.378l-.361-.214-3.741.982.998-3.648-.235-.374a9.86 9.86 0 0 1 -1.51 -5.26c.001-5.45 4.436-9.884 9.888-9.884 2.64 0 5.122 1.03 6.988 2.898a9.825 9.825 0 0 1 2.893 6.994c-.003 5.45-4.437 9.884-9.885 9.884m8.413-18.297A11.815 11.815 0 0 0 12.05 0C5.495 0 .16 5.335.157 11.892c0 2.096.547 4.142 1.588 5.945L.057 24l6.305-1.654a11.882 11.882 0 0 0 5.683 1.448h.005c6.554 0 11.89-5.335 11.893-11.893a11.821 11.821 0 0 0 -3.48 -8.413Z",
                ),
                fill = SolidColor(Color.Black),
            )
        }.build()
    }

    /** Lucide "facebook". */
    val Facebook: ImageVector by lazy {
        lucide(
            "facebook",
            "M18 2h-3a5 5 0 0 0-5 5v3H7v4h3v8h4v-8h3l1-4h-4V7a1 1 0 0 1 1-1h3z",
        )
    }

    /** Lucide "terminal". */
    val Terminal: ImageVector by lazy {
        lucide(
            "terminal",
            "M4 17 L10 11 L4 5",
            "M12 19L20 19",
        )
    }

    /** Lucide "package". */
    val Package: ImageVector by lazy {
        lucide(
            "package",
            "M11 21.73a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73z",
            "M12 22V12",
            "m3.3 7 7.703 4.734a2 2 0 0 0 1.994 0L20.7 7",
            "m7.5 4.27 9 5.15",
        )
    }

    /** Lucide "external-link". */
    val ExternalLink: ImageVector by lazy {
        lucide(
            "external-link",
            "M15 3h6v6",
            "M10 14 21 3",
            "M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6",
        )
    }

    /** Lucide "globe". */
    val Globe: ImageVector by lazy {
        lucide(
            "globe",
            "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0",
            "M12 2a14.5 14.5 0 0 0 0 20 14.5 14.5 0 0 0 0-20",
            "M2 12h20",
        )
    }

    /** Lucide "download". */
    val Download: ImageVector by lazy {
        lucide(
            "download",
            "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4",
            "M7 10 L12 15 L17 10",
            "M12 15L12 3",
        )
    }

    /** Lucide "book-open-check". */
    val BookOpenCheck: ImageVector by lazy {
        lucide(
            "book-open-check",
            "M12 21V7",
            "m16 12 2 2 4-4",
            "M22 6V4a1 1 0 0 0-1-1h-5a4 4 0 0 0-4 4 4 4 0 0 0-4-4H3a1 1 0 0 0-1 1v13a1 1 0 0 0 1 1h6a3 3 0 0 1 3 3 3 3 0 0 1 3-3h6a1 1 0 0 0 1-1v-1.3",
        )
    }

    /** Lucide "bug". */
    val Bug: ImageVector by lazy {
        lucide(
            "bug",
            "m8 2 1.88 1.88",
            "M14.12 3.88 16 2",
            "M9 7.13v-1a3.003 3.003 0 1 1 6 0v1",
            "M12 20c-3.3 0-6-2.7-6-6v-3a4 4 0 0 1 4-4h4a4 4 0 0 1 4 4v3c0 3.3-2.7 6-6 6",
            "M12 20v-9",
            "M6.53 9C4.6 8.8 3 7.1 3 5",
            "M6 13H2",
            "M3 21c0-2.1 1.7-3.9 3.8-4",
            "M20.97 5c0 2.1-1.6 3.8-3.5 4",
            "M22 13h-4",
            "M17.2 17c2.1.1 3.8 1.9 3.8 4",
        )
    }

    /** Lucide "bell". */
    val Bell: ImageVector by lazy {
        lucide(
            "bell",
            "M10.268 21a2 2 0 0 0 3.464 0",
            "M3.262 15.326A1 1 0 0 0 4 17h16a1 1 0 0 0 .74-1.673C19.41 13.956 18 12.499 18 8A6 6 0 0 0 6 8c0 4.499-1.411 5.956-2.738 7.326",
        )
    }

    /** Lucide "shield". */
    val Shield: ImageVector by lazy {
        lucide(
            "shield",
            "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z",
        )
    }

    /** Lucide "smartphone". */
    val Smartphone: ImageVector by lazy {
        lucide(
            "smartphone",
            "M7 2h10a2 2 0 0 1 2 2v16a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-16a2 2 0 0 1 2 -2Z",
            "M12 18h.01",
        )
    }

    /** Lucide "signal". */
    val Signal: ImageVector by lazy {
        lucide(
            "signal",
            "M2 20h.01",
            "M7 20v-4",
            "M12 20v-8",
            "M17 20V8",
            "M22 4v16",
        )
    }

    /** Lucide "coffee". */
    val Coffee: ImageVector by lazy {
        lucide(
            "coffee",
            "M10 2v2",
            "M14 2v2",
            "M16 8a1 1 0 0 1 1 1v8a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4V9a1 1 0 0 1 1-1h14a4 4 0 1 1 0 8h-1",
            "M6 2v2",
        )
    }

    /** Lucide "copy". */
    val Copy: ImageVector by lazy {
        lucide(
            "copy",
            "M10 8h10a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2Z",
            "M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2",
        )
    }

    /** Lucide "linkedin". */
    val Linkedin: ImageVector by lazy {
        lucide(
            "linkedin",
            "M16 8a6 6 0 0 1 6 6v7h-4v-7a2 2 0 0 0-2-2 2 2 0 0 0-2 2v7h-4v-7a6 6 0 0 1 6-6z",
            "M2 9h4v12h-4Z",
            "M2 4a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
        )
    }
}
