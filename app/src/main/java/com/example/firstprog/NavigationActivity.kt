package com.example.firstprog

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.firstprog.databinding.ActivityShellBinding

abstract class NavigationActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
    }

    protected fun showScreen(content: View) {
        val shell = ActivityShellBinding.inflate(layoutInflater)
        shell.screenContent.addView(content)
        setContentView(shell.root)
        ViewCompat.setOnApplyWindowInsetsListener(shell.screenContent) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, 0)
            insets
        }
        shell.bottomNav.selectedItemId = if (this is MainActivity) R.id.home else R.id.timetable
        shell.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.home -> startActivity(Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                R.id.timetable -> openSchedule()
            }
            false // Each Activity owns its selected tab.
        }
        shell.bottomNav.setOnItemReselectedListener {
            if (this !is MainActivity && this !is FormEduActivity) openSchedule()
        }
    }

    protected fun openSchedule() {
        startActivity(Intent(this, FormEduActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }
}
