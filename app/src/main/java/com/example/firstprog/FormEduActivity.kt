package com.example.firstprog

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.firstprog.cache.GroupDirectory
import com.example.firstprog.cache.ScheduleDatabase
import com.example.firstprog.classes.EducationForm
import com.example.firstprog.classes.EducationFormsResponse
import com.example.firstprog.databinding.ActivityFormEduBinding
import com.example.firstprog.network.RetrofitClient
import com.google.android.material.snackbar.Snackbar
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FormEduActivity : NavigationActivity() {
    private lateinit var binding: ActivityFormEduBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFormEduBinding.inflate(layoutInflater)
        showScreen(binding.root)
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.recyclerView.layoutManager = LinearLayoutManager(this)

        loadEducationForms()
    }

    private fun loadEducationForms() {
        binding.progressBar.visibility = View.VISIBLE
        binding.recyclerView.visibility = View.GONE

        val context = applicationContext
        lifecycleScope.launch {
            val forms = withContext(Dispatchers.IO) {
                val dao = ScheduleDatabase.get(context).schedules()
                val gson = Gson()
                try {
                    val response = RetrofitClient.api.getScheduleIniData()
                    require(response.educationForms.isNotEmpty())
                    runCatching { dao.saveDirectory(GroupDirectory(json = gson.toJson(response))) }
                    response.educationForms
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    runCatching {
                        gson.fromJson(dao.directory(), EducationFormsResponse::class.java)?.educationForms
                    }.getOrNull() ?: runCatching {
                        context.resources.openRawResource(R.raw.form_edu).bufferedReader().use {
                            gson.fromJson(it, EducationFormsResponse::class.java).educationForms
                        }
                    }.getOrNull()
                }
            }
            if (forms.isNullOrEmpty()) {
                binding.progressBar.visibility = View.GONE
                Snackbar.make(binding.recyclerView, R.string.schedule_tree_error, Snackbar.LENGTH_LONG).show()
            } else {
                displayForms(forms)
            }
        }
    }

    private fun displayForms(forms: List<EducationForm>) {
        binding.progressBar.visibility = View.GONE
        binding.recyclerView.visibility = View.VISIBLE

        val adapter = SelectionAdapter(forms.map { it.name }) { position ->
            val selectedForm = forms[position]
            val direction = TimetableDirections.showCourses(selectedForm)
            startActivity(Intent(this, CourseActivity::class.java).putExtras(direction.arguments))
        }
        binding.recyclerView.adapter = adapter
    }
}
