package dev.bluehouse.enablevolte.pages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.bluehouse.enablevolte.R
import dev.bluehouse.enablevolte.components.ContentCard
import dev.bluehouse.enablevolte.components.GroupCard
import dev.bluehouse.enablevolte.components.GroupDivider
import dev.bluehouse.enablevolte.components.GroupLabel
import dev.bluehouse.enablevolte.components.IosColors
import dev.bluehouse.enablevolte.components.ListRow
import dev.bluehouse.enablevolte.components.NoteBox
import dev.bluehouse.enablevolte.components.PageEnd
import dev.bluehouse.enablevolte.components.PageTitle
import dev.bluehouse.enablevolte.components.PrimaryPillButton
import dev.bluehouse.enablevolte.components.RowValue
import dev.bluehouse.enablevolte.components.StatusTone
import dev.bluehouse.enablevolte.components.TonalPillButton
import dev.bluehouse.enablevolte.ui.icons.AppIcons
import dev.bluehouse.enablevolte.ui.theme.IosType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where donations go. The number is kept as text: it is copied exactly as written here. */
internal object DonationAccount {
    const val BANK = "People's Bank"
    const val BRANCH = "Dehiattakandiya"
    const val NUMBER = "330200150119288"
    const val NAME = "N.Nirmala"
}

/** The Buy Me A Coffee! tab: the bank account and the LankaQR code. */
@Composable
fun CoffeePage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saved by rememberSaveable { mutableStateOf<String?>(null) }
    var copies by remember { mutableIntStateOf(0) }
    var copied by remember { mutableStateOf(false) }
    val copy: () -> Unit = {
        context.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("Account number", DonationAccount.NUMBER))
        copies++
    }
    LaunchedEffect(copies) {
        if (copies == 0) return@LaunchedEffect
        copied = true
        delay(2_500)
        copied = false
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 14.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageTitle("Buy Me A Coffee!")
        ContentCard {
            Text("Built by one person, for all of us", style = IosType.Headline)
            Text(
                "Pixel IMS 5G is free. If it gave you back VoLTE, LTE+ or 5G, a coffee helps pay for test phones and " +
                    "the time behind the next fix. Any amount is welcome, and the app works the same without one.",
                style = IosType.Subhead,
                color = IosColors.secondaryLabel,
            )
            Text("Thank you from the bottom of my heart. ❤️\n— Nadeeja", style = IosType.Subhead.copy(fontWeight = FontWeight.SemiBold))
        }

        GroupLabel("Bank transfer")
        GroupCard {
            ListRow(
                DonationAccount.NUMBER,
                subtitle = if (copied) "Copied. Paste it in your banking app" else "Account number · tap to copy",
                onClick = copy,
            ) {
                Icon(
                    if (copied) AppIcons.Check else AppIcons.Copy,
                    contentDescription = if (copied) "Copied" else "Copy the account number",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            GroupDivider()
            ListRow("Name") { RowValue(DonationAccount.NAME) }
            GroupDivider()
            ListRow("Bank") { RowValue(DonationAccount.BANK) }
            GroupDivider()
            ListRow("Branch") { RowValue(DonationAccount.BRANCH) }
        }
        PrimaryPillButton(if (copied) "Copied ✓" else "Copy account number", copy, Modifier.fillMaxWidth())

        GroupLabel("LankaQR")
        ContentCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(
                    painterResource(R.drawable.fund_lankaqr),
                    contentDescription = "LankaQR code for donations",
                    modifier = Modifier.padding(top = 6.dp).size(240.dp).clip(RoundedCornerShape(16.dp)).background(Color.White),
                )
                Text("Scan with any LankaQR banking app", style = IosType.Footnote, color = IosColors.secondaryLabel)
            }
            TonalPillButton(
                "Save QR to gallery",
                { scope.launch { saved = withContext(Dispatchers.IO) { saveQrToGallery(context) } } },
                Modifier.fillMaxWidth(),
                small = true,
            )
            saved?.let { NoteBox(it, StatusTone.ACCENT) }
        }
        PageEnd()
    }
}

/** Saves the QR so it can be picked from the gallery in a banking app on this phone. */
private fun saveQrToGallery(context: Context): String = runCatching {
    val bitmap = BitmapFactory.decodeResource(context.resources, R.drawable.fund_lankaqr)
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "Pixel-IMS-5G-LankaQR.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Pixel IMS 5G")
    }
    val uri = requireNotNull(context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
    context.contentResolver.openOutputStream(uri).use { out ->
        check(out != null && bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out))
    }
    "Saved to Pictures › Pixel IMS 5G. Open your banking app's QR scanner and pick it from the gallery."
}.getOrElse { "Could not save the QR: ${it.message ?: "storage refused it"}" }
