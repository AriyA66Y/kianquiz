package com.kianquiz.app.ui.print

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager

/** Hands an immutable snapshot to Android's print framework (Save as PDF or a real printer). */
fun printQuiz(context: Context, jobName: String, snapshot: PrintSnapshot) {
    val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    val attributes = PrintAttributes.Builder()
        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
        .setResolution(PrintAttributes.Resolution("kianquiz", "KianQuiz", 300, 300))
        .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
        .build()
    manager.print(jobName, QuizPrintAdapter(context, snapshot), attributes)
}
