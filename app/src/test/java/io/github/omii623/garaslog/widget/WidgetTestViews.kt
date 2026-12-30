package io.github.omii623.garaslog.widget

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.RemoteViews
import android.widget.TextView

/** Minden szöveg, ami a widgettel a kezdőképernyőhöz kerül: a rejtett nézeteké és a felolvasóé is. */
fun RemoteViews.allTexts(context: Context): List<String> = apply(context, null).allTexts()

fun View.allTexts(): List<String> = buildList {
    contentDescription?.let { add(it.toString()) }
    (this@allTexts as? TextView)?.let { add(it.text.toString()) }
    (this@allTexts as? ViewGroup)?.let { group -> (0 until group.childCount).forEach { addAll(group.getChildAt(it).allTexts()) } }
}
