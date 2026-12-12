package org.mhs.deenlypro.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.mhs.deenlypro.R
import org.mhs.deenlypro.data.Dua
import org.mhs.deenlypro.data.Prefs
import org.mhs.deenlypro.util.TranslitUtil

object DuaSheet {
    fun show(ctx: Context, dua: Dua, categoryName: String) {
        val prefs = Prefs(ctx)
        val dialog = BottomSheetDialog(ctx)
        val view = LayoutInflater.from(ctx).inflate(R.layout.sheet_dua, null)
        view.findViewById<TextView>(R.id.sheet_title).text = dua.title
        var meta = categoryName
        if (dua.repeat > 1) meta += " · " + ctx.getString(R.string.doa_repeat, dua.repeat)
        view.findViewById<TextView>(R.id.sheet_meta).text = meta
        view.findViewById<TextView>(R.id.sheet_arabic).text = dua.arabic

        val formattedTranslit = TranslitUtil.format(dua.translit, prefs.translitStyle)
        view.findViewById<TextView>(R.id.sheet_translit).text = formattedTranslit
        view.findViewById<TextView>(R.id.sheet_translation).text = dua.translation
        val source = view.findViewById<TextView>(R.id.sheet_source)
        if (dua.source.isBlank()) {
            source.visibility = View.GONE
        } else {
            source.text = ctx.getString(R.string.doa_source, dua.source)
        }

        val full = buildString {
            append(dua.title).append("\n\n")
            append(dua.arabic).append("\n\n")
            append(formattedTranslit).append("\n\n")
            append(dua.translation)
            if (dua.source.isNotBlank()) append("\n\n").append(ctx.getString(R.string.doa_source, dua.source))
        }
        view.findViewById<View>(R.id.sheet_copy).setOnClickListener {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(dua.title, full))
            Toast.makeText(ctx, R.string.doa_copied, Toast.LENGTH_SHORT).show()
        }
        view.findViewById<View>(R.id.sheet_share).setOnClickListener {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, dua.title)
                .putExtra(Intent.EXTRA_TEXT, full)
            ctx.startActivity(Intent.createChooser(send, ctx.getString(R.string.doa_share)))
        }
        dialog.setContentView(view)
        dialog.show()
    }
}
