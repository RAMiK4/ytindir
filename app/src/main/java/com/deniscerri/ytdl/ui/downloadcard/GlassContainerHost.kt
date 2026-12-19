package com.deniscerri.ytdl.ui.downloadcard

import android.view.View

/** YTindir: a tab of the download card whose file type the button next to Download changes */
interface GlassContainerHost {
    /** the tab's file types in a menu under [anchor] */
    fun showContainerMenu(anchor: View)
}
