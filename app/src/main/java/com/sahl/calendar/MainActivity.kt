package com.sahl.calendar

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var p: SahlUi.Palette

    private var currentMonth: YearMonth = YearMonth.now()
    private var selectedDate: LocalDate = LocalDate.now()
    private var viewMode: ViewMode = ViewMode.MONTH
    private var searchOpen: Boolean = false
    private var searchQuery: String = ""

    private var calendars: List<DeviceCalendar> = emptyList()
    private var events: List<CalendarEvent> = emptyList()

    private lateinit var rootFrame: FrameLayout
    private lateinit var mainCol: LinearLayout
    private lateinit var headerTitle: TextView
    private lateinit var headerSub: TextView
    private lateinit var searchBar: LinearLayout
    private lateinit var searchInput: EditText
    private lateinit var viewTabs: LinearLayout
    private lateinit var bodyContainer: LinearLayout
    private lateinit var fab: FrameLayout

    private var appliedTheme: String = ""
    private var appliedLang: String = ""

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(SahlUi.localize(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        appliedTheme = prefs.theme
        appliedLang = prefs.lang
        p = SahlUi.palette(this)
        viewMode = prefs.lastViewMode
        SahlUi.edgeToEdge(this)

        buildChrome()
        setContentView(rootFrame)
        SahlUi.applySystemBarAppearance(this, p)
        SahlUi.applyFont(window)

        reloadData()
    }

    override fun onResume() {
        super.onResume()
        if (prefs.theme != appliedTheme || prefs.lang != appliedLang) {
            recreate()
            return
        }
        reloadData()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CALENDAR_PERM) {
            reloadData()
            ReminderScheduler.rescheduleUpcoming(this)
            AgendaWidgetProvider.refreshAll(this)
        }
    }

    private fun fmtNum(s: String) = NumeralFormatter.formatDigits(s, prefs.useArabicNumerals(this))

    private fun requestCalendarPermissions() {
        requestPermissions(
            arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR),
            REQ_CALENDAR_PERM,
        )
    }

    private fun buildChrome() {
        rootFrame = FrameLayout(this).apply {
            setBackgroundColor(p.bg)
        }
        SahlUi.applyInsets(rootFrame)

        mainCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        rootFrame.addView(mainCol, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        // Top Header Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(SahlUi.dp(this@MainActivity, 14), SahlUi.dp(this@MainActivity, 10), SahlUi.dp(this@MainActivity, 10), SahlUi.dp(this@MainActivity, 6))
        }

        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        headerTitle = SahlUi.text(this, "", 20f, p.ink, true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        headerSub = SahlUi.text(this, "", 12f, p.gold, true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        titleCol.addView(headerTitle)
        titleCol.addView(headerSub)
        topBar.addView(titleCol, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))

        // 1-tap Today pill
        val todayPill = SahlUi.pill(this, getString(R.string.today), p.goldSoft, p.gold, p.gold) {
            selectedDate = LocalDate.now()
            currentMonth = YearMonth.from(selectedDate)
            reloadData()
        }
        topBar.addView(todayPill, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            marginEnd = SahlUi.dp(this@MainActivity, 4)
        })

        topBar.addView(SahlUi.iconButton(this, R.drawable.ic_search, getString(R.string.search), p.ink, 38) {
            searchOpen = !searchOpen
            searchBar.visibility = if (searchOpen) View.VISIBLE else View.GONE
            if (!searchOpen) {
                searchQuery = ""
                searchInput.setText("")
            }
            renderBody()
        })

        topBar.addView(SahlUi.iconButton(this, R.drawable.ic_filter, getString(R.string.filter_calendars), p.ink, 38) {
            showCalendarFilterDialog()
        })

        topBar.addView(SahlUi.iconButton(this, R.drawable.ic_settings, getString(R.string.settings), p.ink, 38) {
            startActivity(Intent(this, SettingsActivity::class.java))
        })

        mainCol.addView(topBar)

        // Collapsible Search Bar
        searchBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            val h = SahlUi.dp(this@MainActivity, 12)
            setPadding(h, SahlUi.dp(this@MainActivity, 4), h, SahlUi.dp(this@MainActivity, 4))
            background = SahlUi.shape(p.surface, SahlUi.dp(this@MainActivity, 16), SahlUi.dp(this@MainActivity, 1), p.ring)
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                marginStart = SahlUi.dp(this@MainActivity, 14)
                marginEnd = SahlUi.dp(this@MainActivity, 14)
                bottomMargin = SahlUi.dp(this@MainActivity, 8)
            }
        }
        searchInput = EditText(this).apply {
            hint = getString(R.string.search_hint)
            setHintTextColor(p.muted)
            setTextColor(p.ink)
            textSize = 14f
            background = null
            maxLines = 1
            inputType = InputType.TYPE_CLASS_TEXT
            setPadding(SahlUi.dp(this@MainActivity, 6), SahlUi.dp(this@MainActivity, 6), SahlUi.dp(this@MainActivity, 6), SahlUi.dp(this@MainActivity, 6))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    searchQuery = s?.toString().orEmpty()
                    renderBody()
                }
            })
        }
        searchBar.addView(searchInput, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        searchBar.addView(SahlUi.iconButton(this, R.drawable.ic_close, getString(R.string.close), p.muted, 34) {
            searchInput.setText("")
            searchQuery = ""
            searchOpen = false
            searchBar.visibility = View.GONE
            renderBody()
        })
        mainCol.addView(searchBar)

        // Navigation + View Switcher Row
        val controlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(SahlUi.dp(this@MainActivity, 10), SahlUi.dp(this@MainActivity, 2), SahlUi.dp(this@MainActivity, 14), SahlUi.dp(this@MainActivity, 8))
        }

        val ar = SahlUi.isArabic(this)
        val prevIcon = if (ar) R.drawable.ic_chevron_right else R.drawable.ic_chevron_left
        val nextIcon = if (ar) R.drawable.ic_chevron_left else R.drawable.ic_chevron_right

        controlRow.addView(SahlUi.iconButton(this, prevIcon, getString(R.string.prev_month), p.gold, 34) {
            stepPeriod(-1)
        })
        controlRow.addView(SahlUi.iconButton(this, nextIcon, getString(R.string.next_month), p.gold, 34) {
            stepPeriod(+1)
        })

        viewTabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val pad = SahlUi.dp(this@MainActivity, 3)
            setPadding(pad, pad, pad, pad)
            background = SahlUi.shape(p.surface, SahlUi.dp(this@MainActivity, 20), SahlUi.dp(this@MainActivity, 1), p.ring)
        }
        controlRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        controlRow.addView(viewTabs)
        mainCol.addView(controlRow)

        // Scrollable Body
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
        }
        bodyContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                SahlUi.dp(this@MainActivity, 14),
                SahlUi.dp(this@MainActivity, 2),
                SahlUi.dp(this@MainActivity, 14),
                SahlUi.dp(this@MainActivity, 92),
            )
        }
        scroll.addView(bodyContainer)
        mainCol.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        // Floating Gold Action Button (+)
        val fabSize = SahlUi.dp(this, 56)
        fab = FrameLayout(this).apply {
            background = SahlUi.ripple(SahlUi.oval(p.goldBright), SahlUi.BG_DARK, fabSize / 2)
            elevation = SahlUi.dp(this@MainActivity, 6).toFloat()
            isClickable = true
            isFocusable = true
            contentDescription = getString(R.string.new_event)
            addView(ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_add)
                setColorFilter(SahlUi.BG_DARK)
            }, FrameLayout.LayoutParams(SahlUi.dp(this@MainActivity, 26), SahlUi.dp(this@MainActivity, 26), Gravity.CENTER))
            setOnClickListener {
                if (!CalendarRepository.hasWritePermission(this@MainActivity)) {
                    requestCalendarPermissions()
                } else {
                    showEventEditor(null, selectedDate)
                }
            }
        }
        rootFrame.addView(fab, FrameLayout.LayoutParams(fabSize, fabSize, Gravity.BOTTOM or Gravity.END).apply {
            marginEnd = SahlUi.dp(this@MainActivity, 20)
            bottomMargin = SahlUi.dp(this@MainActivity, 20)
        })
    }

    private fun stepPeriod(delta: Int) {
        when (viewMode) {
            ViewMode.MONTH -> {
                currentMonth = currentMonth.plusMonths(delta.toLong())
                selectedDate = currentMonth.atDay(minOf(selectedDate.dayOfMonth, currentMonth.lengthOfMonth()))
            }
            ViewMode.WEEK -> {
                selectedDate = selectedDate.plusWeeks(delta.toLong())
                currentMonth = YearMonth.from(selectedDate)
            }
            ViewMode.AGENDA -> {
                currentMonth = currentMonth.plusMonths(delta.toLong())
                selectedDate = currentMonth.atDay(1)
            }
        }
        reloadData()
    }

    private fun reloadData() {
        val zone = ZoneId.systemDefault()
        if (CalendarRepository.hasReadPermission(this)) {
            calendars = CalendarRepository.loadCalendars(this)
            val rangeStart = currentMonth.minusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val rangeEnd = currentMonth.plusMonths(2).atEndOfMonth().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            events = CalendarRepository.loadEvents(this, rangeStart, rangeEnd, calendars)
        } else {
            calendars = emptyList()
            events = emptyList()
        }
        updateHeader()
        renderViewTabs()
        renderBody()
    }

    private fun updateHeader() {
        val ar = SahlUi.isArabic(this)
        val useArNums = prefs.useArabicNumerals(this)
        val loc = resources.configuration.locales[0]
        val gregTitle = currentMonth.atDay(1).format(DateTimeFormatter.ofPattern("MMMM yyyy", loc))
        headerTitle.text = NumeralFormatter.formatDigits(gregTitle, useArNums)
        headerSub.text = HijriCalendarEngine.formatMonthRange(currentMonth, prefs.hijriOffset, ar, useArNums)
    }

    private fun renderViewTabs() {
        viewTabs.removeAllViews()
        val tabs = listOf(
            ViewMode.MONTH to getString(R.string.view_month),
            ViewMode.WEEK to getString(R.string.view_week),
            ViewMode.AGENDA to getString(R.string.view_agenda),
        )
        tabs.forEach { (mode, label) ->
            val active = mode == viewMode
            val pill = SahlUi.pill(
                this,
                label,
                if (active) p.goldBright else Color.TRANSPARENT,
                if (active) SahlUi.BG_DARK else p.muted,
            ) {
                if (viewMode != mode) {
                    viewMode = mode
                    prefs.lastViewMode = mode
                    renderViewTabs()
                    renderBody()
                }
            }
            pill.setPadding(SahlUi.dp(this, 12), SahlUi.dp(this, 6), SahlUi.dp(this, 12), SahlUi.dp(this, 6))
            viewTabs.addView(pill)
        }
    }

    private fun visibleEvents(): List<CalendarEvent> =
        CalendarMath.filterEvents(events, prefs.hiddenCalendarIds, searchQuery)

    private fun renderBody() {
        bodyContainer.removeAllViews()

        if (!CalendarRepository.hasReadPermission(this)) {
            renderPermissionBanner()
        }

        if (searchQuery.isNotBlank()) {
            renderSearchResults()
            return
        }

        when (viewMode) {
            ViewMode.MONTH -> renderMonthView()
            ViewMode.WEEK -> renderWeekView()
            ViewMode.AGENDA -> renderAgendaView()
        }
    }

    private fun renderPermissionBanner() {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = SahlUi.dp(this@MainActivity, 14)
            setPadding(pad, pad, pad, pad)
            background = SahlUi.shape(p.surface, SahlUi.dp(this@MainActivity, 18), SahlUi.dp(this@MainActivity, 1), p.gold)
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(this@MainActivity, 12)
            }
        }
        card.addView(SahlUi.text(this, getString(R.string.perm_title), 15f, p.gold, true))
        card.addView(SahlUi.text(this, getString(R.string.perm_body), 12f, p.muted).apply {
            setPadding(0, SahlUi.dp(this@MainActivity, 4), 0, SahlUi.dp(this@MainActivity, 10))
        })
        val btn = SahlUi.pill(this, getString(R.string.grant_permission), p.goldBright, SahlUi.BG_DARK) {
            requestCalendarPermissions()
        }
        card.addView(btn, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        bodyContainer.addView(card)
    }

    private fun renderSearchResults() {
        val filtered = visibleEvents().sortedBy { it.startMillis }
        if (filtered.isEmpty()) {
            bodyContainer.addView(emptyState(getString(R.string.no_search_results)))
            return
        }
        val loc = resources.configuration.locales[0]
        val dateFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", loc)
        filtered.forEach { ev ->
            val d = eventLocalDate(ev)
            bodyContainer.addView(eventCard(ev, datePrefix = fmtNum(d.format(dateFmt))))
        }
    }

    private fun renderMonthView() {
        val weekStart = prefs.weekStart
        val filtered = visibleEvents()
        val hijriOffset = prefs.hijriOffset
        val hijriProminent = prefs.hijriProminent
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()

        val gridCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = SahlUi.dp(this@MainActivity, 8)
            setPadding(pad, pad + SahlUi.dp(this@MainActivity, 2), pad, pad)
            background = SahlUi.shape(p.surface, SahlUi.dp(this@MainActivity, 20), SahlUi.dp(this@MainActivity, 1), p.ring)
        }

        // Weekday header
        val dowRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, SahlUi.dp(this@MainActivity, 6))
        }
        CalendarMath.weekDaysOrdered(weekStart).forEach { dow ->
            dowRow.addView(SahlUi.text(this, getString(CalendarMath.shortDowRes(dow)), 11f, p.muted, true).apply {
                gravity = Gravity.CENTER
                maxLines = 1
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        gridCard.addView(dowRow)

        // Day cells (rows of 7)
        val cells = CalendarMath.buildMonthGrid(currentMonth, weekStart)
        cells.chunked(7).forEach { week ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                    bottomMargin = SahlUi.dp(this@MainActivity, 3)
                }
            }
            week.forEach { cell ->
                val d = cell.date
                val isToday = d == today
                val isSelected = d == selectedDate
                val occ = HijriCalendarEngine.occasionFor(d, hijriOffset)
                val hDay = HijriCalendarEngine.hijriDay(d, hijriOffset)
                val dayEvents = CalendarMath.eventsForDay(filtered, d, zone)

                val bgColor = when {
                    isSelected -> p.goldSoft
                    isToday -> p.greenSoft
                    occ != null && occ.isMajor -> 0x26E5BC54
                    occ == IslamicOccasion.WHITE_DAY -> 0x14E5BC54
                    else -> Color.TRANSPARENT
                }
                val strokeColor = when {
                    isSelected -> p.gold
                    isToday -> p.green
                    else -> Color.TRANSPARENT
                }
                val cellView = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(SahlUi.dp(this@MainActivity, 2), SahlUi.dp(this@MainActivity, 5), SahlUi.dp(this@MainActivity, 2), SahlUi.dp(this@MainActivity, 5))
                    val r = SahlUi.dp(this@MainActivity, 12)
                    background = SahlUi.ripple(
                        SahlUi.shape(bgColor, r, if (strokeColor != Color.TRANSPARENT) SahlUi.dp(this@MainActivity, 1) else 0, strokeColor),
                        p.gold,
                        r,
                    )
                    alpha = if (cell.inCurrentMonth) 1f else 0.35f
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        selectedDate = d
                        if (!cell.inCurrentMonth) {
                            currentMonth = YearMonth.from(d)
                            reloadData()
                        } else {
                            renderBody()
                        }
                    }
                }

                val gregText = fmtNum(d.dayOfMonth.toString())
                val hijriText = fmtNum(hDay.toString())
                val primaryText = if (hijriProminent) hijriText else gregText
                val secondaryText = if (hijriProminent) gregText else hijriText

                val primaryColor = when {
                    isSelected -> p.gold
                    isToday -> p.ink
                    occ != null && occ.isMajor -> p.gold
                    else -> p.ink
                }
                val secondaryColor = when {
                    hijriProminent -> p.muted
                    occ != null -> p.gold
                    else -> p.muted
                }

                cellView.addView(SahlUi.text(this, primaryText, 14f, primaryColor, isToday || isSelected || (occ?.isMajor == true)).apply {
                    gravity = Gravity.CENTER
                })
                cellView.addView(SahlUi.text(this, secondaryText, 10f, secondaryColor, occ?.isMajor == true).apply {
                    gravity = Gravity.CENTER
                })

                // Dots row (events + occasion indicator)
                val dotsRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, SahlUi.dp(this@MainActivity, 7)).apply {
                        topMargin = SahlUi.dp(this@MainActivity, 2)
                    }
                }
                val dotSize = SahlUi.dp(this, 5)
                if (occ != null && occ.isMajor) {
                    dotsRow.addView(View(this).apply {
                        background = SahlUi.oval(p.goldBright)
                        layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                            marginEnd = SahlUi.dp(this@MainActivity, 2)
                        }
                    })
                }
                dayEvents.take(3).forEach { ev ->
                    dotsRow.addView(View(this).apply {
                        background = SahlUi.oval(ev.color)
                        layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                            marginEnd = SahlUi.dp(this@MainActivity, 2)
                        }
                    })
                }
                cellView.addView(dotsRow)

                row.addView(cellView, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            }
            gridCard.addView(row)
        }
        bodyContainer.addView(gridCard)

        // Occasions strip for current month
        val monthOccasions = (1..currentMonth.lengthOfMonth()).mapNotNull { dom ->
            val d = currentMonth.atDay(dom)
            val occ = HijriCalendarEngine.occasionFor(d, hijriOffset)
            if (occ != null && occ.isMajor) {
                fmtNum("${d.dayOfMonth}: ${getString(HijriCalendarEngine.occasionLabelRes(occ))}")
            } else null
        }
        if (monthOccasions.isNotEmpty()) {
            bodyContainer.addView(SahlUi.text(this, monthOccasions.joinToString(" · "), 12f, p.gold, true).apply {
                gravity = Gravity.CENTER
                setPadding(SahlUi.dp(this@MainActivity, 6), SahlUi.dp(this@MainActivity, 10), SahlUi.dp(this@MainActivity, 6), SahlUi.dp(this@MainActivity, 2))
            })
        }

        // Selected Day Panel
        renderSelectedDayPanel(selectedDate, filtered)
    }

    private fun renderSelectedDayPanel(date: LocalDate, filtered: List<CalendarEvent>) {
        val ar = SahlUi.isArabic(this)
        val useArNums = prefs.useArabicNumerals(this)
        val loc = resources.configuration.locales[0]

        val hdr = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(SahlUi.dp(this@MainActivity, 4), SahlUi.dp(this@MainActivity, 16), SahlUi.dp(this@MainActivity, 4), SahlUi.dp(this@MainActivity, 8))
        }
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val greg = NumeralFormatter.formatDigits(date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", loc)), useArNums)
        val hijri = HijriCalendarEngine.formatFull(date, prefs.hijriOffset, ar, useArNums)
        titleCol.addView(SahlUi.text(this, greg, 16f, p.ink, true))
        titleCol.addView(SahlUi.text(this, hijri, 12f, p.gold))
        hdr.addView(titleCol, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))

        val occ = HijriCalendarEngine.occasionFor(date, prefs.hijriOffset)
        if (occ != null) {
            hdr.addView(SahlUi.pill(this, getString(HijriCalendarEngine.occasionLabelRes(occ)), p.goldSoft, p.gold, p.gold))
        }
        bodyContainer.addView(hdr)

        val dayEvents = CalendarMath.eventsForDay(filtered, date, ZoneId.systemDefault())
        if (dayEvents.isEmpty()) {
            bodyContainer.addView(emptyState(getString(R.string.no_events_today)))
        } else {
            dayEvents.forEach { ev -> bodyContainer.addView(eventCard(ev)) }
        }
    }

    private fun renderWeekView() {
        val weekDates = CalendarMath.weekDatesContaining(selectedDate, prefs.weekStart)
        val filtered = visibleEvents()
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()

        val strip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            val pad = SahlUi.dp(this@MainActivity, 6)
            setPadding(pad, pad, pad, pad)
            background = SahlUi.shape(p.surface, SahlUi.dp(this@MainActivity, 18), SahlUi.dp(this@MainActivity, 1), p.ring)
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(this@MainActivity, 12)
            }
        }
        weekDates.forEach { d ->
            val isSel = d == selectedDate
            val isToday = d == today
            val hDay = HijriCalendarEngine.hijriDay(d, prefs.hijriOffset)
            val occ = HijriCalendarEngine.occasionFor(d, prefs.hijriOffset)
            val hasEv = CalendarMath.eventsForDay(filtered, d, zone).isNotEmpty()
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(SahlUi.dp(this@MainActivity, 2), SahlUi.dp(this@MainActivity, 8), SahlUi.dp(this@MainActivity, 2), SahlUi.dp(this@MainActivity, 8))
                val r = SahlUi.dp(this@MainActivity, 12)
                background = SahlUi.ripple(
                    SahlUi.shape(
                        when { isSel -> p.goldBright; isToday -> p.greenSoft; else -> Color.TRANSPARENT },
                        r,
                        if (isToday && !isSel) SahlUi.dp(this@MainActivity, 1) else 0,
                        p.green,
                    ),
                    p.gold,
                    r,
                )
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    selectedDate = d
                    renderBody()
                }
            }
            val fg = if (isSel) SahlUi.BG_DARK else p.ink
            val subFg = if (isSel) SahlUi.BG_DARK else if (occ != null) p.gold else p.muted
            col.addView(SahlUi.text(this, getString(CalendarMath.shortDowRes(d.dayOfWeek)), 10f, subFg, true))
            col.addView(SahlUi.text(this, fmtNum(d.dayOfMonth.toString()), 15f, fg, true).apply {
                setPadding(0, SahlUi.dp(this@MainActivity, 2), 0, 0)
            })
            col.addView(SahlUi.text(this, fmtNum(hDay.toString()), 10f, subFg))
            col.addView(View(this).apply {
                background = SahlUi.oval(if (hasEv) (if (isSel) SahlUi.BG_DARK else p.goldBright) else Color.TRANSPARENT)
                layoutParams = LinearLayout.LayoutParams(SahlUi.dp(this@MainActivity, 5), SahlUi.dp(this@MainActivity, 5)).apply {
                    topMargin = SahlUi.dp(this@MainActivity, 3)
                }
            })
            strip.addView(col, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        bodyContainer.addView(strip)

        // Show selected day first, then rest of the week with headers
        val loc = resources.configuration.locales[0]
        val dateFmt = DateTimeFormatter.ofPattern("EEEE, d MMM", loc)
        weekDates.forEach { d ->
            val dayEvs = CalendarMath.eventsForDay(filtered, d, zone)
            val occ = HijriCalendarEngine.occasionFor(d, prefs.hijriOffset)
            if (d != selectedDate && dayEvs.isEmpty() && occ == null) return@forEach

            val hdr = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(SahlUi.dp(this@MainActivity, 4), SahlUi.dp(this@MainActivity, 10), SahlUi.dp(this@MainActivity, 4), SahlUi.dp(this@MainActivity, 6))
            }
            val dayLabel = NumeralFormatter.formatDigits(d.format(dateFmt), prefs.useArabicNumerals(this))
            val hijriDayStr = HijriCalendarEngine.formatFull(d, prefs.hijriOffset, SahlUi.isArabic(this), prefs.useArabicNumerals(this))
            val labelCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            labelCol.addView(SahlUi.text(this, dayLabel, 14f, if (d == selectedDate || d == today) p.gold else p.ink, true))
            labelCol.addView(SahlUi.text(this, hijriDayStr, 11f, p.muted))
            hdr.addView(labelCol, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            if (occ != null) {
                hdr.addView(SahlUi.pill(this, getString(HijriCalendarEngine.occasionLabelRes(occ)), p.goldSoft, p.gold))
            }
            bodyContainer.addView(hdr)

            if (dayEvs.isEmpty()) {
                bodyContainer.addView(SahlUi.text(this, getString(R.string.no_events_today), 12f, p.muted).apply {
                    setPadding(SahlUi.dp(this@MainActivity, 8), SahlUi.dp(this@MainActivity, 2), 0, SahlUi.dp(this@MainActivity, 6))
                })
            } else {
                dayEvs.forEach { ev -> bodyContainer.addView(eventCard(ev)) }
            }
        }
    }

    private fun renderAgendaView() {
        val filtered = visibleEvents()
        val zone = ZoneId.systemDefault()
        val start = LocalDate.now(zone)
        val loc = resources.configuration.locales[0]
        val dateFmt = DateTimeFormatter.ofPattern("EEEE, d MMMM", loc)
        var renderedAny = false

        for (offset in 0..30) {
            val d = start.plusDays(offset.toLong())
            val dayEvs = CalendarMath.eventsForDay(filtered, d, zone)
            val occ = HijriCalendarEngine.occasionFor(d, prefs.hijriOffset)
            if (dayEvs.isEmpty() && occ == null && offset > 0) continue
            renderedAny = true

            val hdr = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(SahlUi.dp(this@MainActivity, 4), SahlUi.dp(this@MainActivity, 12), SahlUi.dp(this@MainActivity, 4), SahlUi.dp(this@MainActivity, 6))
            }
            val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val gregStr = buildString {
                if (offset == 0) append("${getString(R.string.today)} · ")
                append(NumeralFormatter.formatDigits(d.format(dateFmt), prefs.useArabicNumerals(this@MainActivity)))
            }
            val hijriStr = HijriCalendarEngine.formatFull(d, prefs.hijriOffset, SahlUi.isArabic(this), prefs.useArabicNumerals(this))
            titleCol.addView(SahlUi.text(this, gregStr, 14f, if (offset == 0) p.gold else p.ink, true))
            titleCol.addView(SahlUi.text(this, hijriStr, 11f, p.muted))
            hdr.addView(titleCol, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            if (occ != null) {
                hdr.addView(SahlUi.pill(this, getString(HijriCalendarEngine.occasionLabelRes(occ)), p.goldSoft, p.gold))
            }
            bodyContainer.addView(hdr)

            if (dayEvs.isEmpty()) {
                bodyContainer.addView(SahlUi.text(this, getString(R.string.no_events_today), 12f, p.muted).apply {
                    setPadding(SahlUi.dp(this@MainActivity, 8), SahlUi.dp(this@MainActivity, 2), 0, SahlUi.dp(this@MainActivity, 6))
                })
            } else {
                dayEvs.forEach { ev -> bodyContainer.addView(eventCard(ev)) }
            }
        }

        if (!renderedAny) {
            bodyContainer.addView(emptyState(getString(R.string.no_events)))
        }
    }

    private fun eventLocalDate(ev: CalendarEvent): LocalDate =
        if (ev.allDay) Instant.ofEpochMilli(ev.startMillis).atZone(ZoneOffset.UTC).toLocalDate()
        else Instant.ofEpochMilli(ev.startMillis).atZone(ZoneId.systemDefault()).toLocalDate()

    private fun formatEventTime(ev: CalendarEvent): String {
        if (ev.allDay) return getString(R.string.all_day)
        val zone = ZoneId.systemDefault()
        val fmt = DateTimeFormatter.ofPattern("HH:mm", resources.configuration.locales[0])
        val start = Instant.ofEpochMilli(ev.startMillis).atZone(zone).format(fmt)
        val end = Instant.ofEpochMilli(ev.endMillis).atZone(zone).format(fmt)
        return fmtNum(if (ev.endMillis > ev.startMillis) "$start – $end" else start)
    }

    private fun eventCard(ev: CalendarEvent, datePrefix: String? = null): View {
        val r = SahlUi.dp(this, 16)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val h = SahlUi.dp(this@MainActivity, 12)
            val v = SahlUi.dp(this@MainActivity, 10)
            setPadding(h, v, h, v)
            background = SahlUi.ripple(SahlUi.shape(p.surface, r, SahlUi.dp(this@MainActivity, 1), p.ring), p.gold, r)
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(this@MainActivity, 8)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { showEventDetailDialog(ev) }
        }

        card.addView(View(this).apply {
            background = SahlUi.shape(ev.color, SahlUi.dp(this@MainActivity, 4))
            layoutParams = LinearLayout.LayoutParams(SahlUi.dp(this@MainActivity, 4), SahlUi.dp(this@MainActivity, 36)).apply {
                marginEnd = SahlUi.dp(this@MainActivity, 12)
            }
        })

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(SahlUi.text(this, ev.title.ifBlank { getString(R.string.app_name) }, 14f, p.ink, true).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        })
        val meta = buildString {
            if (!datePrefix.isNullOrBlank()) append("$datePrefix · ")
            append(formatEventTime(ev))
            if (ev.location.isNotBlank()) append(" · ${ev.location}")
        }
        col.addView(SahlUi.text(this, meta, 12f, p.muted).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        if (ev.calendarName.isNotBlank()) {
            col.addView(SahlUi.text(this, ev.calendarName, 10f, ev.color, true).apply {
                setPadding(0, SahlUi.dp(this@MainActivity, 2), 0, 0)
            })
        }
        card.addView(col, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        return card
    }

    private fun emptyState(msg: String): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(SahlUi.dp(this@MainActivity, 16), SahlUi.dp(this@MainActivity, 28), SahlUi.dp(this@MainActivity, 16), SahlUi.dp(this@MainActivity, 28))
        addView(SahlUi.text(this@MainActivity, msg, 13f, p.muted).apply {
            gravity = Gravity.CENTER
        })
    }

    private fun showCalendarFilterDialog() {
        if (!CalendarRepository.hasReadPermission(this)) {
            requestCalendarPermissions()
            return
        }
        if (calendars.isEmpty()) {
            SahlUi.showMessage(this, p, getString(R.string.filter_calendars), getString(R.string.no_calendars_found), listOf(SahlUi.Action(getString(R.string.close), primary = true)))
            return
        }
        val hidden = prefs.hiddenCalendarIds.toMutableSet()
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, SahlUi.dp(this@MainActivity, 12))
        }

        calendars.forEach { cal ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, SahlUi.dp(this@MainActivity, 8), 0, SahlUi.dp(this@MainActivity, 8))
            }
            row.addView(View(this).apply {
                background = SahlUi.oval(cal.color)
                layoutParams = LinearLayout.LayoutParams(SahlUi.dp(this@MainActivity, 12), SahlUi.dp(this@MainActivity, 12)).apply {
                    marginEnd = SahlUi.dp(this@MainActivity, 10)
                }
            })
            val labelCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            labelCol.addView(SahlUi.text(this, cal.displayName, 14f, p.ink, true))
            if (cal.accountName.isNotBlank()) {
                labelCol.addView(SahlUi.text(this, cal.accountName, 11f, p.muted))
            }
            row.addView(labelCol, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            val sw = SahlUi.SahlSwitch(this, p, cal.id !in hidden).apply {
                onToggle = { visible ->
                    if (visible) hidden.remove(cal.id) else hidden.add(cal.id)
                }
            }
            row.addView(sw)
            body.addView(row)
        }

        SahlUi.showDialog(
            this,
            p,
            getString(R.string.filter_calendars),
            body,
            listOf(
                SahlUi.Action(getString(R.string.cancel)),
                SahlUi.Action(getString(R.string.done), primary = true) {
                    prefs.hiddenCalendarIds = hidden
                    AgendaWidgetProvider.refreshAll(this)
                    renderBody()
                },
            ),
        )
    }

    private fun showEventDetailDialog(ev: CalendarEvent) {
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val loc = resources.configuration.locales[0]
        val d = eventLocalDate(ev)
        val dateStr = NumeralFormatter.formatDigits(d.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", loc)), prefs.useArabicNumerals(this))
        val hijriStr = HijriCalendarEngine.formatFull(d, prefs.hijriOffset, SahlUi.isArabic(this), prefs.useArabicNumerals(this))

        body.addView(SahlUi.text(this, dateStr, 14f, p.ink, true))
        body.addView(SahlUi.text(this, hijriStr, 12f, p.gold).apply {
            setPadding(0, SahlUi.dp(this@MainActivity, 2), 0, SahlUi.dp(this@MainActivity, 8))
        })
        body.addView(SahlUi.text(this, formatEventTime(ev), 13f, p.muted))
        if (ev.location.isNotBlank()) {
            body.addView(SahlUi.text(this, ev.location, 13f, p.ink).apply {
                setPadding(0, SahlUi.dp(this@MainActivity, 8), 0, 0)
            })
        }
        if (ev.description.isNotBlank()) {
            body.addView(SahlUi.text(this, ev.description, 13f, p.muted).apply {
                setPadding(0, SahlUi.dp(this@MainActivity, 8), 0, 0)
            })
        }
        if (ev.calendarName.isNotBlank()) {
            body.addView(SahlUi.text(this, ev.calendarName, 11f, ev.color, true).apply {
                setPadding(0, SahlUi.dp(this@MainActivity, 12), 0, 0)
            })
        }

        val actions = mutableListOf<SahlUi.Action>()
        if (ev.calendarWritable && CalendarRepository.hasWritePermission(this)) {
            actions += SahlUi.Action(getString(R.string.delete), danger = true) {
                confirmDeleteEvent(ev)
            }
            actions += SahlUi.Action(getString(R.string.edit), primary = true) {
                showEventEditor(ev, d)
            }
        } else {
            actions += SahlUi.Action(getString(R.string.close), primary = true)
        }
        SahlUi.showDialog(this, p, ev.title.ifBlank { getString(R.string.app_name) }, body, actions)
    }

    private fun confirmDeleteEvent(ev: CalendarEvent) {
        SahlUi.showMessage(
            this,
            p,
            getString(R.string.confirm_delete_title),
            getString(R.string.confirm_delete_body),
            listOf(
                SahlUi.Action(getString(R.string.cancel)),
                SahlUi.Action(getString(R.string.delete), danger = true) {
                    if (CalendarRepository.deleteEvent(this, ev.id)) {
                        Toast.makeText(this, R.string.event_deleted, Toast.LENGTH_SHORT).show()
                        reloadData()
                        AgendaWidgetProvider.refreshAll(this)
                    } else {
                        Toast.makeText(this, R.string.event_error, Toast.LENGTH_SHORT).show()
                    }
                },
            ),
        )
    }

    private fun showEventEditor(existing: CalendarEvent?, defaultDate: LocalDate) {
        val writableCals = calendars.filter { it.writable }
        if (writableCals.isEmpty()) {
            Toast.makeText(this, R.string.no_writable_calendar, Toast.LENGTH_SHORT).show()
            return
        }

        val zone = ZoneId.systemDefault()
        var chosenCalId = existing?.calendarId?.takeIf { id -> writableCals.any { it.id == id } } ?: writableCals.first().id
        var isAllDay = existing?.allDay ?: false
        var startDate = existing?.let { eventLocalDate(it) } ?: defaultDate
        var startTime = existing?.takeIf { !it.allDay }?.let {
            Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalTime().withSecond(0).withNano(0)
        } ?: LocalTime.of(9, 0)
        var endDate = existing?.let {
            if (it.allDay) Instant.ofEpochMilli(maxOf(it.endMillis - 86_400_000L, it.startMillis)).atZone(ZoneOffset.UTC).toLocalDate()
            else Instant.ofEpochMilli(it.endMillis).atZone(zone).toLocalDate()
        } ?: defaultDate
        var endTime = existing?.takeIf { !it.allDay }?.let {
            Instant.ofEpochMilli(it.endMillis).atZone(zone).toLocalTime().withSecond(0).withNano(0)
        } ?: startTime.plusHours(1)
        var reminderMin = existing?.let { CalendarRepository.queryPrimaryReminderMinutes(this, it.id) } ?: prefs.defaultReminderMinutes

        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        fun makeField(hint: String, initial: String, multiline: Boolean = false) = EditText(this).apply {
            this.hint = hint
            setHintTextColor(p.muted)
            setTextColor(p.ink)
            textSize = 14f
            setText(initial)
            val pad = SahlUi.dp(this@MainActivity, 12)
            setPadding(pad, pad, pad, pad)
            background = SahlUi.shape(p.surfaceAlt, SahlUi.dp(this@MainActivity, 12), SahlUi.dp(this@MainActivity, 1), p.ring)
            if (multiline) {
                minLines = 2
                gravity = Gravity.TOP
            } else {
                maxLines = 1
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            }
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(this@MainActivity, 10)
            }
        }

        val titleEt = makeField(getString(R.string.event_title_hint), existing?.title.orEmpty())
        val locEt = makeField(getString(R.string.event_location_hint), existing?.location.orEmpty())
        val descEt = makeField(getString(R.string.event_notes_hint), existing?.description.orEmpty(), multiline = true)
        body.addView(titleEt)
        body.addView(locEt)
        body.addView(descEt)

        // Calendar selector pills
        body.addView(SahlUi.text(this, getString(R.string.field_calendar), 12f, p.muted, true).apply {
            setPadding(0, SahlUi.dp(this@MainActivity, 4), 0, SahlUi.dp(this@MainActivity, 6))
        })
        val calScroll = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(this@MainActivity, 10)
            }
        }
        fun renderCalChips() {
            calScroll.removeAllViews()
            writableCals.take(4).forEachIndexed { idx, cal ->
                val active = cal.id == chosenCalId
                val pill = SahlUi.pill(
                    this,
                    cal.displayName,
                    if (active) cal.color else p.surfaceAlt,
                    if (active) Color.WHITE else p.ink,
                    if (active) 0 else p.ring,
                ) {
                    chosenCalId = cal.id
                    renderCalChips()
                }
                pill.maxLines = 1
                pill.ellipsize = TextUtils.TruncateAt.END
                calScroll.addView(pill, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = SahlUi.dp(this@MainActivity, 6)
                })
            }
        }
        renderCalChips()
        body.addView(calScroll)

        // All-day toggle
        val allDayRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, SahlUi.dp(this@MainActivity, 2), 0, SahlUi.dp(this@MainActivity, 10))
        }
        allDayRow.addView(SahlUi.text(this, getString(R.string.all_day), 14f, p.ink, true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val timeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(this@MainActivity, 10)
            }
        }
        val allDaySwitch = SahlUi.SahlSwitch(this, p, isAllDay).apply {
            onToggle = { checked ->
                isAllDay = checked
                timeRow.visibility = if (checked) View.GONE else View.VISIBLE
            }
        }
        allDayRow.addView(allDaySwitch)
        body.addView(allDayRow)

        // Simple custom +/- date & time steppers (zero AlertDialog / DatePickerDialog)
        val dateDisplayFmt = DateTimeFormatter.ofPattern("d MMM yyyy", resources.configuration.locales[0])
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm", resources.configuration.locales[0])

        fun makeStepper(label: String, valueText: () -> String, onMinus: () -> Unit, onPlus: () -> Unit): LinearLayout {
            lateinit var valTv: TextView
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(SahlUi.dp(this@MainActivity, 8), SahlUi.dp(this@MainActivity, 6), SahlUi.dp(this@MainActivity, 8), SahlUi.dp(this@MainActivity, 6))
                background = SahlUi.shape(p.surfaceAlt, SahlUi.dp(this@MainActivity, 12), SahlUi.dp(this@MainActivity, 1), p.ring)
                addView(SahlUi.text(this@MainActivity, label, 10f, p.muted, true).apply { gravity = Gravity.CENTER })
                val inner = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val minus = SahlUi.pill(this@MainActivity, "−", Color.TRANSPARENT, p.gold) {
                    onMinus(); valTv.text = valueText()
                }
                valTv = SahlUi.text(this@MainActivity, valueText(), 13f, p.ink, true).apply { gravity = Gravity.CENTER }
                val plus = SahlUi.pill(this@MainActivity, "+", Color.TRANSPARENT, p.gold) {
                    onPlus(); valTv.text = valueText()
                }
                inner.addView(minus)
                inner.addView(valTv, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                inner.addView(plus)
                addView(inner)
            }
        }

        val dateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(this@MainActivity, 8)
            }
        }
        dateRow.addView(
            makeStepper(
                getString(R.string.field_start),
                { fmtNum(startDate.format(dateDisplayFmt)) },
                { startDate = startDate.minusDays(1); if (endDate.isBefore(startDate)) endDate = startDate },
                { startDate = startDate.plusDays(1); if (endDate.isBefore(startDate)) endDate = startDate },
            ),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        body.addView(dateRow)

        timeRow.visibility = if (isAllDay) View.GONE else View.VISIBLE
        timeRow.addView(
            makeStepper(
                getString(R.string.field_start),
                { fmtNum(startTime.format(timeFmt)) },
                { startTime = startTime.minusMinutes(30) },
                { startTime = startTime.plusMinutes(30) },
            ),
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = SahlUi.dp(this@MainActivity, 6) },
        )
        timeRow.addView(
            makeStepper(
                getString(R.string.field_end),
                { fmtNum(endTime.format(timeFmt)) },
                { endTime = endTime.minusMinutes(30) },
                { endTime = endTime.plusMinutes(30) },
            ),
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f),
        )
        body.addView(timeRow)

        // Reminder selector pills
        body.addView(SahlUi.text(this, getString(R.string.field_reminder), 12f, p.muted, true).apply {
            setPadding(0, SahlUi.dp(this@MainActivity, 2), 0, SahlUi.dp(this@MainActivity, 6))
        })
        val remOptions = listOf(0 to getString(R.string.reminder_none), 10 to fmtNum("10m"), 15 to fmtNum("15m"), 30 to fmtNum("30m"), 60 to fmtNum("1h"))
        val remRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun renderRemChips() {
            remRow.removeAllViews()
            remOptions.forEachIndexed { idx, (mins, label) ->
                val active = reminderMin == mins
                val pill = SahlUi.pill(
                    this,
                    label,
                    if (active) p.goldBright else p.surfaceAlt,
                    if (active) SahlUi.BG_DARK else p.ink,
                    if (active) 0 else p.ring,
                ) {
                    reminderMin = mins
                    renderRemChips()
                }
                remRow.addView(pill, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = SahlUi.dp(this@MainActivity, 4)
                })
            }
        }
        renderRemChips()
        body.addView(remRow)

        var editorDialog: android.app.Dialog? = null
        editorDialog = SahlUi.showDialog(
            this,
            p,
            if (existing == null) getString(R.string.new_event) else getString(R.string.edit_event),
            body,
            listOf(
                SahlUi.Action(getString(R.string.cancel)),
                SahlUi.Action(getString(R.string.save), primary = true, dismiss = false) {
                    val title = titleEt.text.toString().trim()
                    if (title.isEmpty()) {
                        Toast.makeText(this, R.string.event_title_required, Toast.LENGTH_SHORT).show()
                        return@Action
                    }
                    val (dtStart, dtEnd) = if (isAllDay) {
                        val s = startDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                        val e = maxOf(endDate, startDate).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                        s to e
                    } else {
                        val s = LocalDateTime.of(startDate, startTime).atZone(zone).toInstant().toEpochMilli()
                        val eDate = if (endTime.isAfter(startTime)) startDate else startDate.plusDays(1)
                        val e = LocalDateTime.of(eDate, endTime).atZone(zone).toInstant().toEpochMilli()
                        s to e
                    }
                    val ok = if (existing == null) {
                        CalendarRepository.insertEvent(this, chosenCalId, title, descEt.text.toString(), locEt.text.toString(), dtStart, dtEnd, isAllDay, reminderMin) != null
                    } else {
                        CalendarRepository.updateEvent(this, existing.id, chosenCalId, title, descEt.text.toString(), locEt.text.toString(), dtStart, dtEnd, isAllDay, reminderMin)
                    }
                    if (ok) {
                        Toast.makeText(this, R.string.event_saved, Toast.LENGTH_SHORT).show()
                        selectedDate = startDate
                        currentMonth = YearMonth.from(startDate)
                        reloadData()
                        ReminderScheduler.rescheduleUpcoming(this)
                        AgendaWidgetProvider.refreshAll(this)
                        editorDialog?.dismiss()
                    } else {
                        Toast.makeText(this, R.string.event_error, Toast.LENGTH_SHORT).show()
                    }
                },
            ),
        )
    }

    companion object {
        private const val REQ_CALENDAR_PERM = 401
    }
}
