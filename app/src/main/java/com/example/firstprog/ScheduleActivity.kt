package com.example.firstprog

import android.os.Bundle
import android.text.format.DateUtils
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView
import com.example.firstprog.cache.ScheduleDbHelper
import com.example.firstprog.cache.ScheduleLoadResult
import com.example.firstprog.cache.ScheduleRepository
import com.example.firstprog.cache.ScheduleSource
import com.example.firstprog.network.DaySchedule
import com.example.firstprog.network.RetrofitClient
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScheduleActivity : AppCompatActivity() {

    private lateinit var toolbar: MaterialToolbar
    private lateinit var progressBar: ProgressBar
    private lateinit var rvSchedule: RecyclerView
    private lateinit var tvEmpty: TextView
    private lateinit var repository: ScheduleRepository
    private var loadJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_schedule)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.scheduleRoot)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val groupId = intent.getIntExtra("EXTRA_GROUP_ID", -1)
        val groupName = intent.getStringExtra("EXTRA_GROUP_NAME") ?: ""

        if (groupId == -1) {
            finish()
            return
        }

        repository = ScheduleRepository(
            cacheStore = ScheduleDbHelper(this),
            fetchFromNetwork = { id -> RetrofitClient.api.getGroupSchedule(id) }
        )

        toolbar = findViewById(R.id.toolbar)
        toolbar.title = groupName
        toolbar.setNavigationOnClickListener { finish() }
        toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_refresh) {
                loadSchedule(groupId, forceRefresh = true)
                true
            } else {
                false
            }
        }

        progressBar = findViewById(R.id.progressBar)
        rvSchedule = findViewById(R.id.rvSchedule)
        tvEmpty = findViewById(R.id.tvEmpty)

        rvSchedule.layoutManager = LinearLayoutManager(this)

        loadSchedule(groupId, forceRefresh = false)
    }

    private fun loadSchedule(groupId: Int, forceRefresh: Boolean) {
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
                val result = repository.getSchedule(groupId, forceRefresh = forceRefresh)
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

        if (result.source == ScheduleSource.CACHE_STALE_OFFLINE) {
            Snackbar.make(
                findViewById(R.id.scheduleRoot),
                R.string.schedule_offline_snackbar,
                Snackbar.LENGTH_LONG
            ).show()
        }
    }

    private fun formatSubtitle(source: ScheduleSource, updatedAt: Long): String {
        val timeText = formatTimestamp(updatedAt)
        return when (source) {
            ScheduleSource.CACHE_STALE_OFFLINE -> getString(R.string.schedule_offline_subtitle, timeText)
            ScheduleSource.NETWORK, ScheduleSource.CACHE_FRESH -> {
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
