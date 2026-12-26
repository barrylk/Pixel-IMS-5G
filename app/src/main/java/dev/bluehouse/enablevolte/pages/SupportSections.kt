package dev.bluehouse.enablevolte.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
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
import dev.bluehouse.enablevolte.components.GroupCard
import dev.bluehouse.enablevolte.components.GroupLabel
import dev.bluehouse.enablevolte.components.ListRow

private const val SANJANA_FACEBOOK = "https://www.facebook.com/share/1A6pZhnFNU/"

/** Special thanks. Donations are on the Buy Me A Coffee! page. */
@Composable
fun SpecialThanks() {
    val context = LocalContext.current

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
}
