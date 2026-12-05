package com.example.stressguard

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.example.stressguard.data.ReceivedShareRow
import com.example.stressguard.data.SharedAlertRow
import com.example.stressguard.data.SharedPredictionRow
import com.example.stressguard.data.SharedVitalDay
import com.example.stressguard.data.SharedWeekRow
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.charts.BarLineChartBase
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.Legend
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.ValueFormatter
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Charts and cards for a remote, read-only dashboard. No owner's data is stored on this phone. */
internal class SharedDashboardVisuals(
    private val activity: AppCompatActivity,
    private val content: LinearLayout,
) {
    private val colorLow get() = color(R.color.stress_low)
    private val colorHigh get() = color(R.color.stress_high)
    private val colorAxis get() = color(R.color.chart_axis_text)
    private val colorGrid get() = color(R.color.chart_grid)

    fun overview(share: ReceivedShareRow, latest: SharedPredictionRow?, onRefresh: () -> Unit) {
        val card = panel(null, null, R.color.brand_softer, R.color.outline)
        addText(card, "SHARED WITH YOU", 11f, R.color.brand, bold = true)
        addText(card, "${share.owner_label}'s wellness view", 23f, R.color.text_primary, bold = true, top = 7)
        addText(card, "Read-only synced history · Access until ${date(share.access_expires_at)}", 13f, R.color.text_secondary, top = 8)

        val status = latest?.let { if (isElevated(it.label)) "Elevated stress estimate" else "No elevated stress detected" }
            ?: "Waiting for the first synced reading"
        addText(card, status, 17f, if (latest != null && isElevated(latest.label)) R.color.stress_high else R.color.stress_low,
            bold = true, top = 18)
        if (latest != null) {
            addText(card, "Measured ${date(latest.recorded_at)} · Uploaded ${date(latest.created_at)}", 12f, R.color.text_secondary, top = 5)
        }

        val refresh = MaterialButton(activity).apply {
            text = "Refresh readings"
            isAllCaps = false
            minHeight = dp(48)
            setOnClickListener { onRefresh() }
        }
        card.addView(refresh, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(14) })
    }

    fun stressChart(week: List<SharedWeekRow>) {
        val days = lastSevenDays()
        val byDay = week.associateBy { it.day }
        val visible = days.mapNotNull { byDay[it.toString()] }
        val count = visible.sumOf { it.reading_count }
        val elevated = visible.sumOf { it.stressed_count }
        val daysWithData = visible.count { it.reading_count > 0 }
        val card = panel("Stress readings", if (count == 0L) "Past seven UTC days" else
            "$elevated of $count readings elevated · $daysWithData days with data")

        if (count == 0L) {
            addText(card, "No readings have synced in the past seven days.", 14f, R.color.text_secondary, top = 12)
            return
        }

        val entries = days.mapIndexed { index, day ->
            val row = byDay[day.toString()]
            val total = (row?.reading_count ?: 0L).toFloat()
            val high = (row?.stressed_count ?: 0L).coerceAtMost(row?.reading_count ?: 0L).toFloat()
            BarEntry(index.toFloat(), floatArrayOf(total - high, high))
        }
        val set = BarDataSet(entries, "").apply {
            colors = listOf(colorLow, colorHigh)
            stackLabels = arrayOf("Not elevated", "Elevated")
            setDrawValues(false)
        }
        val chart = BarChart(activity).apply {
            data = BarData(set).apply { barWidth = 0.55f }
            style(days)
            axisLeft.axisMinimum = 0f
            legend.apply {
                isEnabled = true
                textColor = colorAxis
                textSize = 11f
                form = Legend.LegendForm.CIRCLE
                formSize = 8f
                horizontalAlignment = Legend.LegendHorizontalAlignment.LEFT
            }
            contentDescription = days.joinToString(". ") { day ->
                val row = byDay[day.toString()]
                "${day.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))}: " +
                    if (row == null || row.reading_count == 0L) "no readings" else
                        "${row.stressed_count} elevated of ${row.reading_count} readings"
            }
            invalidate()
        }
        card.addView(chart, LinearLayout.LayoutParams(-1, dp(210)).apply { topMargin = dp(12) })
        addText(card, "Bar height shows synced readings; the red segment shows elevated estimates. Gaps mean no data.",
            12f, R.color.text_secondary, top = 6)
    }

    fun latestVitals(latest: SharedPredictionRow?) {
        val card = panel("Latest vitals", "Values used for the most recent synced estimate")
        if (latest == null) {
            addText(card, "No vital readings have synced yet.", 14f, R.color.text_secondary, top = 12)
            return
        }
        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        metric(row, "Heart rate", latest.heart_rate.toInt().toString(), "bpm", R.drawable.ic_heart,
            R.color.metric_heart, R.color.metric_heart_soft, end = 8)
        metric(row, "Steps", latest.daily_steps.toString(), "daily", R.drawable.ic_steps,
            R.color.metric_steps, R.color.metric_steps_soft, end = 8)
        metric(row, "Sleep", String.format(Locale.getDefault(), "%.1f", latest.sleep_hours), "hours", R.drawable.ic_sleep,
            R.color.metric_sleep, R.color.metric_sleep_soft)
        addText(card, "Sleep may be an assumed value if the owner's phone has no recent sleep record.",
            12f, R.color.text_secondary, top = 12)
        if (latest.out_of_training_range) {
            addText(card, "One or more inputs were outside the model's training range.",
                12f, R.color.warning, top = 8)
        }
    }

    fun vitalCharts(vitals: List<SharedVitalDay>) {
        val days = lastSevenDays()
        val byDay = vitals.associateBy { it.day }
        val points = days.mapIndexedNotNull { index, day -> byDay[day.toString()]?.let { index to it } }
        if (points.size < 2) {
            val card = panel("Vital trends", "Daily averages from synced readings")
            addText(card, "A trend appears after readings have synced on at least two days.",
                14f, R.color.text_secondary, top = 12)
            return
        }

        val segments = contiguous(points)
        val heart = segments.map { segment -> lineSet(segment.map { (index, row) ->
            Entry(index.toFloat(), row.averageHeartRate)
        }, "Heart rate", R.color.metric_heart) }
        val sleep = segments.map { segment -> lineSet(segment.map { (index, row) ->
            Entry(index.toFloat(), row.averageSleepHours)
        }, "Sleep", R.color.metric_sleep).apply {
            axisDependency = com.github.mikephil.charting.components.YAxis.AxisDependency.RIGHT
        } }
        val vitalCard = panel("Heart rate and sleep", "Daily averages · separate scales")
        val vitalChart = LineChart(activity).apply {
            data = LineData().apply { (heart + sleep).forEach(::addDataSet) }
            style(days)
            axisLeft.resetAxisMinimum()
            axisRight.apply {
                isEnabled = true
                axisMinimum = 0f
                setDrawGridLines(false)
                setDrawAxisLine(false)
                textColor = colorAxis
                textSize = 10f
            }
            legend.isEnabled = false
            contentDescription = points.joinToString(". ") { (index, row) ->
                "${days[index].format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))}: " +
                    "${row.averageHeartRate.toInt()} beats per minute and " +
                    "${String.format(Locale.getDefault(), "%.1f", row.averageSleepHours)} hours sleep"
            }
            invalidate()
        }
        vitalCard.addView(vitalChart, LinearLayout.LayoutParams(-1, dp(190)).apply { topMargin = dp(12) })
        legend(vitalCard, listOf("Heart rate (bpm)" to R.color.metric_heart, "Sleep (hours)" to R.color.metric_sleep))
        addText(vitalCard, "A missing day has no point or connecting line. Sleep may be an assumed model input.",
            12f, R.color.text_secondary, top = 8)

        val stepsCard = panel("Activity level", "Daily average step input used by the model")
        val steps = segments.map { segment -> lineSet(segment.map { (index, row) ->
            Entry(index.toFloat(), row.averageActivityLevel)
        }, "Activity level", R.color.metric_steps).apply {
            setDrawFilled(segment.size > 1)
            fillDrawable = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(
                ColorUtils.setAlphaComponent(color(R.color.metric_steps), 90),
                ColorUtils.setAlphaComponent(color(R.color.metric_steps), 0),
            ))
        } }
        val stepsChart = LineChart(activity).apply {
            data = LineData().apply { steps.forEach(::addDataSet) }
            style(days)
            axisLeft.axisMinimum = 0f
            legend.isEnabled = false
            contentDescription = points.joinToString(". ") { (index, row) ->
                "${days[index].format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))}: " +
                    "${row.averageActivityLevel.toInt()} average activity steps"
            }
            invalidate()
        }
        stepsCard.addView(stepsChart, LinearLayout.LayoutParams(-1, dp(175)).apply { topMargin = dp(12) })
        addText(stepsCard, "Only days with synced readings are plotted.", 12f, R.color.text_secondary, top = 8)
    }

    fun alerts(alerts: List<SharedAlertRow>) {
        val card = panel("Recent alerts", "Recorded high-stress alerts, not live notifications")
        if (alerts.isEmpty()) {
            addText(card, "No high-stress alerts have synced.", 14f, R.color.text_secondary, top = 12)
        }
        alerts.forEach { alert ->
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(13) })
            row.addView(View(activity).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(colorHigh)
                }
            }, LinearLayout.LayoutParams(dp(9), dp(9)))
            row.addView(text("Alert recorded · ${date(alert.fired_at)}", 13f, R.color.text_secondary),
                LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(10) })
        }
    }

    private fun metric(row: LinearLayout, title: String, value: String, unit: String, icon: Int,
                       accent: Int, background: Int, end: Int = 0) {
        val tile = MaterialCardView(activity).apply {
            radius = dp(12).toFloat()
            setCardBackgroundColor(color(background))
        }
        val inner = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), dp(11), dp(8), dp(11))
        }
        tile.addView(inner)
        inner.addView(ImageView(activity).apply {
            setImageResource(icon)
            setColorFilter(color(accent))
            contentDescription = null
        }, LinearLayout.LayoutParams(dp(20), dp(20)))
        addText(inner, title, 12f, R.color.text_secondary, top = 9)
        addText(inner, value, 20f, R.color.text_primary, bold = true, top = 2)
        addText(inner, unit, 11f, R.color.text_secondary)
        row.addView(tile, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(end) })
    }

    private fun panel(title: String?, caption: String?, background: Int = R.color.surface_analytics,
                      outline: Int = R.color.outline_analytics): LinearLayout {
        val card = MaterialCardView(activity).apply {
            radius = dp(16).toFloat()
            strokeWidth = dp(1)
            strokeColor = color(outline)
            setCardBackgroundColor(color(background))
        }
        val inner = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(17), dp(17), dp(17))
        }
        card.addView(inner)
        content.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        if (title != null) addText(inner, title, 18f, R.color.text_primary, bold = true)
        if (caption != null) addText(inner, caption, 13f, R.color.text_secondary, top = 3)
        return inner
    }

    private fun addText(parent: LinearLayout, value: String, size: Float, colorId: Int,
                        bold: Boolean = false, top: Int = 0): TextView = text(value, size, colorId, bold).also {
        parent.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })
    }

    private fun text(value: String, size: Float, colorId: Int, bold: Boolean = false) = TextView(activity).apply {
        text = value
        textSize = size
        setTextColor(color(colorId))
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setLineSpacing(dp(2).toFloat(), 1f)
    }

    private fun lineSet(entries: List<Entry>, title: String, colorId: Int) = LineDataSet(entries, title).apply {
        color = color(colorId)
        setCircleColor(color(colorId))
        lineWidth = 2.2f
        circleRadius = 3.5f
        setDrawCircleHole(false)
        setDrawValues(false)
        mode = LineDataSet.Mode.LINEAR
    }

    private fun contiguous(points: List<Pair<Int, SharedVitalDay>>): List<List<Pair<Int, SharedVitalDay>>> {
        val segments = mutableListOf<MutableList<Pair<Int, SharedVitalDay>>>()
        points.forEach { point ->
            val current = segments.lastOrNull()
            if (current == null || point.first != current.last().first + 1) {
                segments.add(mutableListOf(point))
            } else {
                current.add(point)
            }
        }
        return segments
    }

    private fun legend(parent: LinearLayout, items: List<Pair<String, Int>>) {
        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        parent.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        items.forEach { (label, colorId) ->
            row.addView(View(activity).apply {
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color(colorId)) }
            }, LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginStart = dp(8) })
            row.addView(text(label, 12f, R.color.text_secondary), LinearLayout.LayoutParams(-2, -2).apply {
                marginStart = dp(6)
                marginEnd = dp(8)
            })
        }
    }

    private fun BarLineChartBase<*>.style(days: List<LocalDate>) {
        description.isEnabled = false
        setNoDataText("")
        setTouchEnabled(false)
        setScaleEnabled(false)
        setDrawGridBackground(false)
        setExtraOffsets(4f, 8f, 4f, 8f)
        xAxis.apply {
            position = XAxis.XAxisPosition.BOTTOM
            setDrawGridLines(false)
            setDrawAxisLine(false)
            granularity = 1f
            textColor = colorAxis
            textSize = 10f
            yOffset = 8f
            axisMinimum = -0.5f
            axisMaximum = days.size - 0.5f
            valueFormatter = object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String = days.getOrNull(value.toInt())
                    ?.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault()))?.take(2) ?: ""
            }
        }
        axisLeft.apply {
            setDrawAxisLine(false)
            gridColor = colorGrid
            gridLineWidth = 1f
            enableGridDashedLine(6f, 6f, 0f)
            textColor = colorAxis
            textSize = 10f
        }
        axisRight.isEnabled = false
    }

    private fun lastSevenDays(): List<LocalDate> {
        val today = LocalDate.now(ZoneOffset.UTC)
        return (6 downTo 0).map { today.minusDays(it.toLong()) }
    }

    private fun isElevated(label: String) =
        label.trim().lowercase().replace('-', '_').replace(' ', '_') in setOf("stressed", "high_stress")

    private fun date(value: String): String = runCatching {
        DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm a", Locale.getDefault())
            .withZone(ZoneId.systemDefault()).format(Instant.parse(value))
    }.getOrDefault("unknown time")

    private fun dp(value: Int) = SharingViews.dp(activity, value)
    private fun color(id: Int) = ContextCompat.getColor(activity, id)
}
