package com.example.firstprog

import android.content.Intent
import android.os.Bundle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.firstprog.databinding.ActivityGroupBinding

class GroupActivity : NavigationActivity() {
    private lateinit var binding: ActivityGroupBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityGroupBinding.inflate(layoutInflater)
        showScreen(binding.root)
        val args = GroupActivityArgs.fromBundle(requireNotNull(intent.extras))
        val course = args.course
        binding.toolbar.title = "${course.number} курс"
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.recyclerView.layoutManager = LinearLayoutManager(this)

        val groups = course.groups
        val adapter = SelectionAdapter(groups.map { it.name }) { position ->
            val selectedGroup = groups[position]
            val direction = TimetableDirections.showSchedule(selectedGroup.id, selectedGroup.name)
            startActivity(Intent(this, ScheduleActivity::class.java).putExtras(direction.arguments))
        }
        binding.recyclerView.adapter = adapter
    }
}
