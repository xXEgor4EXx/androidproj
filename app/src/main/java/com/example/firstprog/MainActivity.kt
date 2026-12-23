package com.example.firstprog

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.example.firstprog.databinding.ActivityMainBinding
import com.google.android.material.snackbar.Snackbar

class MainActivity : NavigationActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityMainBinding.inflate(layoutInflater)
        showScreen(binding.root)
        val btn = binding.buttonToast
        btn.setOnClickListener {
            Toast.makeText(this, "Test", Toast.LENGTH_LONG).show()
        }

        val btn2 = binding.buttonSnack
        btn2.setOnClickListener {
            Snackbar.make(it, "Снээээк!!!", Snackbar.LENGTH_SHORT).show()
        }

        val editText = binding.editText1
        val buttonSub = binding.buttonToSecond

        buttonSub.setOnClickListener {
            val inputText = editText.text.toString().trim()
            if (inputText.isEmpty()) {
                editText.error = "Поле пустое!"
            } else {
                val intent = Intent(this, SecondActivity::class.java).apply {
                    putExtra("USER_TEXT", inputText)
                }
                startActivity(intent)
            }
        }

        binding.btnToSched.setOnClickListener {
            openSchedule()
        }
    }
}
