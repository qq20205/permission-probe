package org.doubao.probe

import android.view.View

interface ProbeSection {
    fun view(): View
    fun refresh() {}
    fun onResume() {}
    fun onPause() {}
}
