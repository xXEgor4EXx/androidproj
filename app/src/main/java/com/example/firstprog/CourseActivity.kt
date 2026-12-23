package com.example.firstprog

import android.content.Intent
import android.os.Bundle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.firstprog.databinding.ActivityCourseBinding

class CourseActivity : NavigationActivity() {
    private lateinit var binding: ActivityCourseBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCourseBinding.inflate(layoutInflater)
        showScreen(binding.root)
        val args = CourseActivityArgs.fromBundle(requireNotNull(intent.extras))
        val form = args.form
        binding.toolbar.title = form.name
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.recyclerView.layoutManager = LinearLayoutManager(this)

        val courses = form.courses
        val adapter = SelectionAdapter(courses.map { "${it.number} курс" }) { position ->
            val selectedCourse = courses[position]
            val direction = TimetableDirections.showGroups(selectedCourse)
            startActivity(Intent(this, GroupActivity::class.java).putExtras(direction.arguments))
        }
        binding.recyclerView.adapter = adapter
    }
}
