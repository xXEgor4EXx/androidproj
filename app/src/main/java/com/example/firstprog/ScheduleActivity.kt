package com.example.firstprog

import android.os.Bundle
import android.text.format.DateUtils
import android.view.View
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView
import com.example.firstprog.cache.ScheduleDatabase
import com.example.firstprog.cache.ScheduleLoadResult
import com.example.firstprog.cache.ScheduleRepository
import com.example.firstprog.cache.ScheduleSource
import com.example.firstprog.databinding.ActivityScheduleBinding
import com.example.firstprog.network.DaySchedule
import com.example.firstprog.network.RetrofitClient
import com.google.android.material.snackbar.Snackbar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ScheduleActivity : NavigationActivity() {
    private lateinit var binding: ActivityScheduleBinding
    private val toolbar get() = binding.toolbar
    private val progressBar get() = binding.progressBar
    private val rvSchedule get() = binding.rvSchedule
    private val tvEmpty get() = binding.tvEmpty
    private lateinit var repository: ScheduleRepository
    private var loadJob: Job? = null


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityScheduleBinding.inflate(layoutInflater)
        showScreen(binding.root)
        val args = ScheduleActivityArgs.fromBundle(requireNotNull(intent.extras))
        val groupId = args.groupId
        val groupName = args.groupName

        repository = ScheduleRepository(
            cacheStore = ScheduleDatabase.get(this).schedules(),
            fetchFromNetwork = { id -> RetrofitClient.api.getGroupSchedule(id) }
        )

        toolbar.title = groupName
        toolbar.setNavigationOnClickListener { finish() }
        toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_refresh) {
                loadSchedule(groupId)
                true
            } else {
                false
            }
        }

        rvSchedule.layoutManager = LinearLayoutManager(this)

        loadSchedule(groupId)
    }

    private fun loadSchedule(groupId: Int) {
        loadJob?.cancel()
        val hasDisplayedData = rvSchedule.adapter != null && rvSchedule.visibility == View.VISIBLE

        if (!hasDisplayedData) {
            progressBar.visibility = View.VISIBLE
            rvSchedule.visibility = View.GONE
            tvEmpty.visibility = View.GONE
        } else {
            progressBar.visibility = View.VISIBLE
        }

        loadJob = lifecycleScope.launch {
            try {
                val result = repository.getSchedule(groupId)
                progressBar.visibility = View.GONE
                renderResult(result)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                progressBar.visibility = View.GONE
                if (hasDisplayedData) {
                    Snackbar.make(rvSchedule, R.string.schedule_refresh_error, Snackbar.LENGTH_SHORT).show()
                } else {
                    tvEmpty.text = getString(R.string.schedule_load_error)
                    tvEmpty.visibility = View.VISIBLE
                    rvSchedule.visibility = View.GONE
                }
            }
        }
    }

    private fun renderResult(result: ScheduleLoadResult) {
        toolbar.subtitle = formatSubtitle(result.source, result.updatedAt)

        val allDays = result.response.months
            .flatMap { it.sched }
            .filter { it.lessons.isNotEmpty() }

        if (allDays.isNotEmpty()) {
            rvSchedule.adapter = ScheduleDayAdapter(allDays)
            rvSchedule.visibility = View.VISIBLE
            tvEmpty.visibility = View.GONE
            scrollToToday(rvSchedule, allDays)
        } else {
            tvEmpty.text = getString(R.string.schedule_empty)
            tvEmpty.visibility = View.VISIBLE
            rvSchedule.visibility = View.GONE
        }

        if (!result.saved) {
            Snackbar.make(binding.root, R.string.schedule_save_error, Snackbar.LENGTH_LONG).show()
        } else if (result.source == ScheduleSource.CACHE_STALE_OFFLINE) {
            Snackbar.make(
                binding.root,
                R.string.schedule_offline_snackbar,
                Snackbar.LENGTH_LONG
            ).show()
        }
    }

    private fun formatSubtitle(source: ScheduleSource, updatedAt: Long): String {
        val timeText = formatTimestamp(updatedAt)
        return when (source) {
            ScheduleSource.CACHE_STALE_OFFLINE -> getString(R.string.schedule_offline_subtitle, timeText)
            ScheduleSource.NETWORK -> {
                if (DateUtils.isToday(updatedAt)) {
                    val onlyTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(updatedAt))
                    getString(R.string.schedule_updated_today, onlyTime)
                } else {
                    getString(R.string.schedule_updated_date, timeText)
                }
            }
        }
    }

    private fun formatTimestamp(timestamp: Long): String {
        val pattern = if (DateUtils.isToday(timestamp)) "HH:mm" else "dd.MM в HH:mm"
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestamp))
    }

    private fun scrollToToday(recyclerView: RecyclerView, days: List<DaySchedule>) {
        val sdf = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
        val todayString = sdf.format(Date())
        val todayIndex = days.indexOfFirst { it.datePair.trim() == todayString }

        if (todayIndex != -1) {
            recyclerView.post {
                val smoothScroller = object : LinearSmoothScroller(recyclerView.context) {
                    override fun getVerticalSnapPreference(): Int = SNAP_TO_START
                }
                smoothScroller.targetPosition = todayIndex
                recyclerView.layoutManager?.startSmoothScroll(smoothScroller)
            }
        }
    }
}
