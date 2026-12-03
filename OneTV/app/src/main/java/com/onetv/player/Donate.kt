package com.onetv.player

import android.content.Context
import androidx.compose.runtime.Composable

/**
 * Credits and licence page (in the upstream project this was the donation page).
 * ONE TV shows no payment links: the upstream author's accounts must not appear in this build.
 */
@Composable
internal fun DonateSection(@Suppress("UNUSED_PARAMETER") ctx: Context) {
    SectionTitle("Quellen & Lizenz")
    Hint("ONE TV ist freie Software unter der GNU General Public License v3 (GPL-3.0). Der Quelltext dieser Fassung liegt im Repository des Projekts.")
    Hint("Basiert auf IPVIO Stream (github.com/Emrodev/IPVIO-Stream), GPL-3.0. Dank an den ursprünglichen Autor und alle Mitwirkenden.")
    Hint("Name, Logo und Gestaltung von ONE TV sind nicht Teil der GPL und dürfen nicht für andere Fassungen verwendet werden.")
    Hint("Bibliotheken: AndroidX/Jetpack Compose, Media3 (Apache 2.0), OkHttp, Coil (Apache 2.0), Jellyfin FFmpeg-Decoder (GPL-3.0), Schrift Thmanyah Sans (SIL Open Font License).")
}
