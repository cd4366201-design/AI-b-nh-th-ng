package com.omniai.app

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class OmniApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
    }
}
