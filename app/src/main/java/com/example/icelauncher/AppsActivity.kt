package com.example.icelauncher

import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class AppsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = AppUtil.dp(this, 16)
        val scroll = ScrollView(this).apply {
            setBackgroundResource(R.drawable.bg_ice)
            setPadding(pad, pad, pad, pad)
            overScrollMode = ScrollView.OVER_SCROLL_NEVER
        }
        val grid = GridLayout(this).apply { columnCount = 6 }
        scroll.addView(grid)

        for (app in AppUtil.load(this)) {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(AppUtil.dp(this@AppsActivity, 6), AppUtil.dp(this@AppsActivity, 10),
                    AppUtil.dp(this@AppsActivity, 6), AppUtil.dp(this@AppsActivity, 10))
                layoutParams = GridLayout.LayoutParams().apply {
                    width = AppUtil.dp(this@AppsActivity, 120)
                    height = ViewGroup.LayoutParams.WRAP_CONTENT
                }
            }
            val icon = ImageView(this).apply {
                setImageDrawable(app.loadIcon(packageManager))
                layoutParams = LinearLayout.LayoutParams(
                    AppUtil.dp(this@AppsActivity, 64), AppUtil.dp(this@AppsActivity, 64))
            }
            val title = TextView(this).apply {
                text = AppUtil.label(this@AppsActivity, app)
                setTextColor(0xFFFFFFFF.toInt())
                textSize = 14f
                maxLines = 1
                gravity = Gravity.CENTER
            }
            cell.addView(icon)
            cell.addView(title)
            cell.setOnClickListener { AppUtil.open(this, app) }
            grid.addView(cell)
        }

        setContentView(scroll)
    }
}
