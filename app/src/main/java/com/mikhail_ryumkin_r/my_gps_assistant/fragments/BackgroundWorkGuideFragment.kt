package com.mikhail_ryumkin_r.my_gps_assistant.fragments

import android.os.Bundle
import android.view.View
import android.webkit.WebView
import androidx.fragment.app.Fragment
import com.mikhail_ryumkin_r.my_gps_assistant.R

class BackgroundWorkGuideFragment : Fragment(R.layout.fragment_background_work_guide) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val guide = view as WebView
        guide.settings.apply {
            blockNetworkLoads = true
            allowFileAccess = false
            allowContentAccess = false
            builtInZoomControls = true
            displayZoomControls = false
        }
        guide.loadUrl("file:///android_asset/background_work_guide/index.html")
    }

    override fun onDestroyView() {
        (view as? WebView)?.destroy()
        super.onDestroyView()
    }
}
