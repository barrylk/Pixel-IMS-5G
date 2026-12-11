package dev.bluehouse.enablevolte.pages

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.bluehouse.enablevolte.R
import dev.bluehouse.enablevolte.UpdateManager
import dev.bluehouse.enablevolte.components.Chevron
import dev.bluehouse.enablevolte.components.ContentCard
import dev.bluehouse.enablevolte.components.GroupCard
import dev.bluehouse.enablevolte.components.GroupLabel
import dev.bluehouse.enablevolte.components.IosColors
import dev.bluehouse.enablevolte.components.ListRow
import dev.bluehouse.enablevolte.components.NoteBox
import dev.bluehouse.enablevolte.components.StatusTone
import dev.bluehouse.enablevolte.components.TonalPillButton
import dev.bluehouse.enablevolte.ui.theme.IosType

private const val SANJANA_FACEBOOK = "https://www.facebook.com/share/1A6pZhnFNU/"

/** Special thanks and the LankaQR funding card. */
@Composable
fun SupportSections() {
    val context = LocalContext.current
    var saved by rememberSaveable { mutableStateOf<String?>(null) }

    GroupLabel("Special thanks")
    GroupCard {
        ListRow(
            "Sanjana Perera",
            subtitle = "S & R Technologies and Cellular. He lent his Pixel 10 Pro XL so the Pixel 10 5G issue could be found and fixed in this app. Thank you!",
            onClick = { UpdateManager.open(context, SANJANA_FACEBOOK) },
            leading = {
                Box(
                    Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1877F2)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_facebook), contentDescription = "Facebook", Modifier.size(19.dp), tint = Color.White)
                }
            },
        ) { Chevron() }
    }

    GroupLabel("Fund this project")
    ContentCard {
        Text("Built by one person, for all of us", style = IosType.Headline)
        Text(
            "Pixel IMS 5G has been free from the start. It started as a way to get VoLTE and 5G working on Pixels " +
                "in Sri Lanka, and it grew because of you: every bug report, every tester, every \"it works now!\" message.",
            style = IosType.Subhead,
            color = IosColors.secondaryLabel,
        )
        Text(
            "Behind each fix are late nights, borrowed phones and long walks to the nearest 5G tower to test one more time. " +
                "If this app gave you back calls, LTE+ or 5G, your support, big or small, tells me it was worth it, " +
                "and it lets me keep going.",
            style = IosType.Subhead,
            color = IosColors.secondaryLabel,
        )
        NoteBox(
            "Current goal: a better development setup, so new fixes, new Pixels and new features reach you faster.",
            StatusTone.ACCENT,
        )
        Text(
            "Every contribution brings that goal closer. Thank you from the bottom of my heart. ❤️ — Nadeeja",
            style = IosType.Subhead.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
        )
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Image(
                painterResource(R.drawable.fund_lankaqr),
                contentDescription = "LankaQR code for contributions",
                modifier = Modifier.padding(top = 6.dp).size(240.dp).clip(RoundedCornerShape(16.dp)).background(Color.White),
            )
            Text("Scan with any LankaQR banking app", style = IosType.Footnote, color = IosColors.secondaryLabel)
        }
        TonalPillButton(
            "Save QR to gallery",
            { saved = saveQrToGallery(context) },
            Modifier.fillMaxWidth(),
            small = true,
        )
        saved?.let { NoteBox(it, StatusTone.ACCENT) }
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
