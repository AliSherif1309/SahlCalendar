package com.sahl.calendar

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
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
    private var prayers: List<PrayerSlot> = emptyList()

    private var touchStartX = 0f
    private var touchStartY = 0f
    private var touchSlop = 0
    private var swipeConsumed = false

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
        touchSlop = ViewConfiguration.get(this).scaledTouchSlop

        buildChrome()
        setContentView(rootFrame)
        SahlUi.applySystemBarAppearance(this, p)
        SahlUi.applyFont(window)

        reloadData()
        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchStartX = ev.rawX
                touchStartY = ev.rawY
                swipeConsumed = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!swipeConsumed && !searchOpen) {
                    val dx = ev.rawX - touchStartX
                    val dy = ev.rawY - touchStartY
                    val threshold = SahlUi.dp(this, 72)
                    if (kotlin.math.abs(dx) > threshold && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.8f && kotlin.math.abs(dx) > touchSlop * 2) {
                        swipeConsumed = true
                        val ar = SahlUi.isArabic(this)
                        val delta = if (dx < 0) (if (ar) -1 else +1) else (if (ar) +1 else -1)
                        stepPeriod(delta, animate = true)
                    }
                }
            }
        }
        return super.dispatchTouchEvent(ev)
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
            refreshWidgets()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_IMPORT_ICS && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            importIcsFromUri(uri)
        }
    }

    private fun refreshWidgets() {
        AgendaWidgetProvider.refreshAll(this)
        MonthWidgetProvider.refreshAll(this)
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
        headerSub = SahlUi.text(this, "", 12f, p.green, true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        titleCol.addView(headerTitle)
        titleCol.addView(headerSub)
        topBar.addView(titleCol, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))

        // 1-tap Today pill
        val todayPill = SahlUi.pill(this, getString(R.string.today), p.greenSoft, p.green, p.green) {
            selectedDate = LocalDate.now()
            currentMonth = YearMonth.from(selectedDate)
            reloadData()
        }
        topBar.addView(todayPill, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            marginEnd = SahlUi.dp(this@MainActivity, 4)
        })

        topBar.addView(SahlUi.iconButton(this, R.drawable.ic_moon, getString(R.string.converter_title), p.gold, 38) {
            ConverterSheet.show(this, p, prefs, selectedDate) { target ->
                selectedDate = target
                currentMonth = YearMonth.from(target)
                reloadData()
            }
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

        controlRow.addView(SahlUi.iconButton(this, prevIcon, getString(R.string.prev_month), p.green, 34) {
            stepPeriod(-1)
        })
        controlRow.addView(SahlUi.iconButton(this, nextIcon, getString(R.string.next_month), p.green, 34) {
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

        // Floating Emerald Action Button (+)
        val fabSize = SahlUi.dp(this, 56)
        fab = FrameLayout(this).apply {
            background = SahlUi.ripple(SahlUi.oval(p.green), Color.WHITE, fabSize / 2)
            elevation = SahlUi.dp(this@MainActivity, 6).toFloat()
            isClickable = true
            isFocusable = true
            contentDescription = getString(R.string.new_event)
            addView(ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_add)
                setColorFilter(Color.WHITE)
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

    private fun stepPeriod(delta: Int, animate: Boolean = false) {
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
        if (animate) {
            val ar = SahlUi.isArabic(this)
            val dir = if (delta > 0) 1f else -1f
            val offset = SahlUi.dp(this, 28) * dir * (if (ar) -1f else 1f)
            bodyContainer.alpha = 0.65f
            bodyContainer.translationX = offset
            bodyContainer.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(190L)
                .setInterpolator(android.view.animation.DecelerateInterpolator())
                .start()
        }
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
        prayers = PrayerTimesBridge.loadPrayers(this)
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
                if (active) p.green else Color.TRANSPARENT,
                if (active) Color.WHITE else p.muted,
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
            background = SahlUi.shape(p.surface, SahlUi.dp(this@MainActivity, 18), SahlUi.dp(this@MainActivity, 1), p.ring)
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(this@MainActivity, 12)
            }
        }
        card.addView(SahlUi.text(this, getString(R.string.perm_title), 15f, p.ink, true))
        card.addView(SahlUi.text(this, getString(R.string.perm_body), 12f, p.muted).apply {
            setPadding(0, SahlUi.dp(this@MainActivity, 4), 0, SahlUi.dp(this@MainActivity, 10))
        })
        val btn = SahlUi.pill(this, getString(R.string.grant_permission), p.green, Color.WHITE) {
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
        val virtEnabled = prefs.virtuousDaysEnabled
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()

        // Compact next-countdown pill (1-tap opens Converter & Countdowns sheet on Countdowns tab)
        renderNextCountdownPill(today)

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
                val virt = if (virtEnabled) VirtuousDaysEngine.evaluate(d, hijriOffset) else null
                val hDay = HijriCalendarEngine.hijriDay(d, hijriOffset)
                val dayEvents = CalendarMath.eventsForDay(filtered, d, zone)

                val bgColor = when {
                    isSelected -> p.greenSoft
                    isToday -> p.greenSoft
                    virt?.isForbiddenFasting == true -> 0x24E2C25B
                    occ != null && occ.isMajor -> 0x24E2C25B
                    virt != null && virt.tags.contains(VirtuousDayKind.WHITE_DAY) -> 0x161E8A70
                    occ == IslamicOccasion.WHITE_DAY -> 0x14E2C25B
                    else -> Color.TRANSPARENT
                }
                val strokeColor = when {
                    isSelected -> p.green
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
                        p.green,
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
                    isSelected -> p.green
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
                        background = SahlUi.oval(p.gold)
                        layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                            marginEnd = SahlUi.dp(this@MainActivity, 2)
                        }
                    })
                } else if (virt != null && virt.primaryTag != null) {
                    val virtDotColor = when {
                        virt.isForbiddenFasting -> p.gold
                        virt.isRecommendedSpecificFast -> p.green
                        virt.tags.contains(VirtuousDayKind.LAST_TEN_NIGHTS) -> p.gold
                        else -> Color.TRANSPARENT
                    }
                    if (virtDotColor != Color.TRANSPARENT) {
                        dotsRow.addView(View(this).apply {
                            background = SahlUi.oval(virtDotColor)
                            layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                                marginEnd = SahlUi.dp(this@MainActivity, 2)
                            }
                        })
                    }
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
        titleCol.addView(SahlUi.text(this, hijri, 12f, p.green))
        hdr.addView(titleCol, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))

        val occ = HijriCalendarEngine.occasionFor(date, prefs.hijriOffset)
        val hijriMonth = HijriCalendarEngine.hijriMonth(date, prefs.hijriOffset)
        val badgeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (date.dayOfWeek == java.time.DayOfWeek.FRIDAY) {
            badgeRow.addView(SahlUi.pill(this, getString(R.string.virt_friday_badge), p.goldSoft, p.gold, p.gold).apply {
                textSize = 10f
                setPadding(SahlUi.dp(this@MainActivity, 9), SahlUi.dp(this@MainActivity, 4), SahlUi.dp(this@MainActivity, 9), SahlUi.dp(this@MainActivity, 4))
            })
        }
        if (occ != null) {
            badgeRow.addView(SahlUi.pill(this, getString(HijriCalendarEngine.occasionLabelRes(occ)), p.goldSoft, p.gold, p.gold).apply {
                textSize = 10f
                setPadding(SahlUi.dp(this@MainActivity, 9), SahlUi.dp(this@MainActivity, 4), SahlUi.dp(this@MainActivity, 9), SahlUi.dp(this@MainActivity, 4))
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                if (badgeRow.childCount > 0) marginStart = SahlUi.dp(this@MainActivity, 5)
            })
        } else if (hijriMonth == 9) {
            badgeRow.addView(SahlUi.pill(this, getString(R.string.virt_ramadan_badge), p.goldSoft, p.gold, p.gold).apply {
                textSize = 10f
                setPadding(SahlUi.dp(this@MainActivity, 9), SahlUi.dp(this@MainActivity, 4), SahlUi.dp(this@MainActivity, 9), SahlUi.dp(this@MainActivity, 4))
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                if (badgeRow.childCount > 0) marginStart = SahlUi.dp(this@MainActivity, 5)
            })
        }
        val dayEvents = CalendarMath.eventsForDay(filtered, date, ZoneId.systemDefault())
        if (dayEvents.isNotEmpty()) {
            val countPill = SahlUi.pill(this, fmtNum(dayEvents.size.toString()), p.greenSoft, p.green, p.green)
            badgeRow.addView(countPill, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                if (badgeRow.childCount > 0) marginStart = SahlUi.dp(this@MainActivity, 6)
            })
        }
        if (badgeRow.childCount > 0) {
            hdr.addView(badgeRow)
        }
        bodyContainer.addView(hdr)

        if (prefs.virtuousDaysEnabled) {
            val virt = VirtuousDaysEngine.evaluate(date, prefs.hijriOffset)
            if (virt.tags.isNotEmpty()) {
                bodyContainer.addView(virtuousDayCard(virt))
            }
        }

        val dayPrayers = if (prefs.effectiveShowPrayerBands(this)) {
            PrayerConflictGuard.filterFardPrayers(PrayerTimesBridge.prayersForDate(prayers, date))
        } else {
            emptyList()
        }
        if (dayEvents.isEmpty() && dayPrayers.isEmpty()) {
            bodyContainer.addView(emptyState(getString(R.string.no_events_today)))
        } else {
            renderDayTimeline(dayEvents, dayPrayers)
            if (dayEvents.isEmpty()) {
                bodyContainer.addView(emptyState(getString(R.string.no_events_today)))
            }
        }
    }

    private fun renderNextCountdownPill(today: LocalDate) {
        val ar = SahlUi.isArabic(this)
        val useArNums = prefs.useArabicNumerals(this)
        val islamic = CountdownEngine.upcomingIslamicCountdowns(today, prefs.hijriOffset) {
            getString(HijriCalendarEngine.occasionLabelRes(it))
        }
        val personal = CountdownEngine.customCountdownItems(today, prefs.customCountdowns)
            .filter { it.daysRemaining >= 0 }
        val next = (islamic + personal).minByOrNull { it.daysRemaining } ?: return
        val daysStr = when {
            next.daysRemaining == 0L -> getString(R.string.countdown_today)
            next.daysRemaining == 1L -> getString(R.string.countdown_one_day)
            else -> getString(R.string.countdown_days_left, fmtNum(next.daysRemaining.toString()))
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val h = SahlUi.dp(this@MainActivity, 12)
            val v = SahlUi.dp(this@MainActivity, 7)
            setPadding(h, v, h, v)
            val r = SahlUi.dp(this@MainActivity, 14)
            background = SahlUi.ripple(
                SahlUi.shape(
                    if (next.isIslamic) p.goldSoft else p.greenSoft,
                    r,
                    SahlUi.dp(this@MainActivity, 1),
                    if (next.isIslamic) p.gold else p.green,
                ),
                if (next.isIslamic) p.gold else p.green,
                r,
            )
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(this@MainActivity, 10)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                ConverterSheet.show(this@MainActivity, p, prefs, next.targetDate, initialTab = 1) { target ->
                    selectedDate = target
                    currentMonth = YearMonth.from(target)
                    reloadData()
                }
            }
        }
        row.addView(
            SahlUi.text(this, next.title, 12f, if (next.isIslamic) p.gold else p.green, true).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = SahlUi.dp(this@MainActivity, 8) },
        )
        val badgeText = NumeralFormatter.formatDigits(daysStr, useArNums)
        row.addView(SahlUi.text(this, badgeText, 11f, if (next.isIslamic) p.gold else p.green, true))
        bodyContainer.addView(row)
    }

    private fun renderDayTimeline(dayEvents: List<CalendarEvent>, dayPrayers: List<PrayerSlot>) {
        val fardPrayers = PrayerConflictGuard.filterFardPrayers(dayPrayers)
        if (fardPrayers.isEmpty()) {
            dayEvents.forEach { ev -> bodyContainer.addView(eventCard(ev)) }
            return
        }
        val allDayEvents = dayEvents.filter { it.allDay }
        allDayEvents.forEach { ev -> bodyContainer.addView(eventCard(ev)) }

        val entries = mutableListOf<Pair<Long, View>>()
        dayEvents.filterNot { it.allDay }.forEach { ev ->
            entries += ev.startMillis to eventCard(ev)
        }
        fardPrayers.forEach { slot ->
            entries += slot.timeMillis to prayerDivider(slot)
        }
        entries.sortBy { it.first }
        entries.forEach { (_, view) -> bodyContainer.addView(view) }
    }

    private fun prayerDivider(slot: PrayerSlot): View {
        val zone = ZoneId.systemDefault()
        val ar = SahlUi.isArabic(this)
        val useArNums = prefs.useArabicNumerals(this)
        val fard = PrayerConflictGuard.classifyFard(slot.name)
        val isJumuah = PrayerConflictGuard.isFridayJumuah(slot, zone)
        val displayName = if (fard != null) {
            PrayerConflictGuard.localizedPrayerName(fard, isJumuah, ar)
        } else {
            slot.name
        }
        val rawTime = Instant.ofEpochMilli(slot.timeMillis).atZone(zone)
            .format(DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.US))
        val timeStr = NumeralFormatter.formatDigits(
            if (ar) rawTime.replace("AM", "ص").replace("PM", "م") else rawTime,
            useArNums,
        )
        val nowMs = System.currentTimeMillis()
        val nextUpcoming = PrayerConflictGuard.filterFardPrayers(prayers).firstOrNull { it.timeMillis > nowMs }
        val isNext = nextUpcoming != null && nextUpcoming.timeMillis == slot.timeMillis && nextUpcoming.name == slot.name
        val accent = if (isNext || isJumuah) p.gold else p.green
        val bg = if (isNext || isJumuah) p.goldSoft else p.greenSoft
        val borderColor = Color.argb(if (isNext) 140 else 75, Color.red(accent), Color.green(accent), Color.blue(accent))

        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val h = SahlUi.dp(this@MainActivity, 11)
            val v = SahlUi.dp(this@MainActivity, 6)
            setPadding(h, v, h, v)
            background = SahlUi.shape(bg, SahlUi.dp(this@MainActivity, 12), SahlUi.dp(this@MainActivity, 1), borderColor)
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(this@MainActivity, 7)
            }

            addView(View(this@MainActivity).apply {
                background = SahlUi.oval(accent)
                layoutParams = LinearLayout.LayoutParams(SahlUi.dp(this@MainActivity, if (isNext) 8 else 6), SahlUi.dp(this@MainActivity, if (isNext) 8 else 6)).apply {
                    marginEnd = SahlUi.dp(this@MainActivity, 8)
                }
            })

            addView(SahlUi.text(this@MainActivity, displayName, 12f, accent, true).apply {
                layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
            })

            if (isNext) {
                addView(SahlUi.pill(this@MainActivity, getString(R.string.next_prayer), p.surface, accent, borderColor).apply {
                    textSize = 9.5f
                    setPadding(SahlUi.dp(this@MainActivity, 7), SahlUi.dp(this@MainActivity, 2), SahlUi.dp(this@MainActivity, 7), SahlUi.dp(this@MainActivity, 2))
                }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                    marginEnd = SahlUi.dp(this@MainActivity, 8)
                })
            }

            addView(SahlUi.text(this@MainActivity, timeStr, 12f, accent, true))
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
                        when { isSel -> p.green; isToday -> p.greenSoft; else -> Color.TRANSPARENT },
                        r,
                        if (isToday && !isSel) SahlUi.dp(this@MainActivity, 1) else 0,
                        p.green,
                    ),
                    p.green,
                    r,
                )
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    selectedDate = d
                    renderBody()
                }
            }
            val fg = if (isSel) Color.WHITE else p.ink
            val subFg = if (isSel) Color.WHITE else if (occ != null) p.gold else p.muted
            col.addView(SahlUi.text(this, getString(CalendarMath.shortDowRes(d.dayOfWeek)), 10f, subFg, true))
            col.addView(SahlUi.text(this, fmtNum(d.dayOfMonth.toString()), 15f, fg, true).apply {
                setPadding(0, SahlUi.dp(this@MainActivity, 2), 0, 0)
            })
            col.addView(SahlUi.text(this, fmtNum(hDay.toString()), 10f, subFg))
            col.addView(View(this).apply {
                background = SahlUi.oval(if (hasEv) (if (isSel) Color.WHITE else p.gold) else Color.TRANSPARENT)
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
            labelCol.addView(SahlUi.text(this, dayLabel, 14f, if (d == selectedDate || d == today) p.green else p.ink, true))
            labelCol.addView(SahlUi.text(this, hijriDayStr, 11f, p.muted))
            hdr.addView(labelCol, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            if (occ != null) {
                hdr.addView(SahlUi.pill(this, getString(HijriCalendarEngine.occasionLabelRes(occ)), p.goldSoft, p.gold))
            }
            bodyContainer.addView(hdr)

            if (dayEvs.isEmpty()) {
                val dp = if (prefs.effectiveShowPrayerBands(this)) {
                    PrayerConflictGuard.filterFardPrayers(PrayerTimesBridge.prayersForDate(prayers, d))
                } else emptyList()
                if (dp.isNotEmpty()) renderDayTimeline(emptyList(), dp)
                bodyContainer.addView(SahlUi.text(this, getString(R.string.no_events_today), 12f, p.muted).apply {
                    setPadding(SahlUi.dp(this@MainActivity, 8), SahlUi.dp(this@MainActivity, 2), 0, SahlUi.dp(this@MainActivity, 6))
                })
            } else {
                val dp = if (prefs.effectiveShowPrayerBands(this)) {
                    PrayerConflictGuard.filterFardPrayers(PrayerTimesBridge.prayersForDate(prayers, d))
                } else emptyList()
                renderDayTimeline(dayEvs, dp)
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
            val dayPrayers = if (prefs.effectiveShowPrayerBands(this)) {
                PrayerConflictGuard.filterFardPrayers(PrayerTimesBridge.prayersForDate(prayers, d))
            } else emptyList()
            val occ = HijriCalendarEngine.occasionFor(d, prefs.hijriOffset)
            if (dayEvs.isEmpty() && dayPrayers.isEmpty() && occ == null && offset > 0) continue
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
            titleCol.addView(SahlUi.text(this, gregStr, 14f, if (offset == 0) p.green else p.ink, true))
            titleCol.addView(SahlUi.text(this, hijriStr, 11f, p.muted))
            hdr.addView(titleCol, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            if (occ != null) {
                hdr.addView(SahlUi.pill(this, getString(HijriCalendarEngine.occasionLabelRes(occ)), p.goldSoft, p.gold))
            }
            bodyContainer.addView(hdr)

            if (dayEvs.isEmpty() && dayPrayers.isEmpty()) {
                bodyContainer.addView(SahlUi.text(this, getString(R.string.no_events_today), 12f, p.muted).apply {
                    setPadding(SahlUi.dp(this@MainActivity, 8), SahlUi.dp(this@MainActivity, 2), 0, SahlUi.dp(this@MainActivity, 6))
                })
            } else {
                renderDayTimeline(dayEvs, dayPrayers)
                if (dayEvs.isEmpty()) {
                    bodyContainer.addView(SahlUi.text(this, getString(R.string.no_events_today), 12f, p.muted).apply {
                        setPadding(SahlUi.dp(this@MainActivity, 8), SahlUi.dp(this@MainActivity, 2), 0, SahlUi.dp(this@MainActivity, 6))
                    })
                }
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
            background = SahlUi.ripple(SahlUi.shape(p.surface, r, SahlUi.dp(this@MainActivity, 1), p.ring), p.green, r)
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
            val freq = RruleCodec.freqOf(ev.rrule)
            if (freq != RecurrenceFreq.NONE) append(" · ${getString(RruleCodec.labelRes(freq))}")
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

    private fun virtuousBadgeColors(info: VirtuousDayInfo): Triple<Int, Int, Int> = when (info.badgeStyle) {
        VirtuousBadgeStyle.FORBIDDEN_CELEBRATION -> Triple(p.goldSoft, p.gold, p.gold)
        VirtuousBadgeStyle.OBLIGATORY_FAST -> Triple(p.goldSoft, p.gold, p.gold)
        VirtuousBadgeStyle.SUNNAH_FAST -> Triple(p.greenSoft, p.green, p.green)
        VirtuousBadgeStyle.VIRTUOUS_WINDOW -> Triple(p.surfaceAlt, p.green, p.ring)
        VirtuousBadgeStyle.NONE -> Triple(p.surfaceAlt, p.muted, p.ring)
    }

    private fun virtuousStatusText(info: VirtuousDayInfo): String = when {
        info.isForbiddenFasting -> getString(R.string.virt_status_forbidden)
        info.isObligatoryFasting -> getString(R.string.virt_status_obligatory)
        info.isRecommendedSpecificFast -> getString(R.string.virt_status_sunnah)
        info.tags.contains(VirtuousDayKind.SHAWWAL_WINDOW) -> getString(R.string.virt_status_window)
        else -> ""
    }

    private fun virtuousDayCard(info: VirtuousDayInfo): View {
        val (bg, fg, stroke) = virtuousBadgeColors(info)
        val r = SahlUi.dp(this, 16)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val h = SahlUi.dp(this@MainActivity, 14)
            val v = SahlUi.dp(this@MainActivity, 10)
            setPadding(h, v, h, v)
            background = SahlUi.ripple(SahlUi.shape(bg, r, SahlUi.dp(this@MainActivity, 1), stroke), fg, r)
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(this@MainActivity, 10)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { showVirtuousDayDialog(info) }
        }
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titles = info.tags.map { getString(it.titleRes) }.joinToString(" · ")
        topRow.addView(SahlUi.text(this, titles, 13f, fg, true).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
            marginEnd = SahlUi.dp(this@MainActivity, 8)
        })
        val status = virtuousStatusText(info)
        if (status.isNotEmpty()) {
            topRow.addView(SahlUi.pill(this, status, p.surface, fg, stroke).apply {
                textSize = 10f
                setPadding(SahlUi.dp(this@MainActivity, 8), SahlUi.dp(this@MainActivity, 3), SahlUi.dp(this@MainActivity, 8), SahlUi.dp(this@MainActivity, 3))
            })
        }
        card.addView(topRow)
        val primary = info.primaryTag
        if (primary != null) {
            card.addView(SahlUi.text(this, "${getString(primary.sourceRes)} · ${getString(R.string.virt_tap_details)}", 11f, p.muted).apply {
                setPadding(0, SahlUi.dp(this@MainActivity, 4), 0, 0)
            })
        }
        return card
    }

    private fun showVirtuousDayDialog(info: VirtuousDayInfo) {
        val ar = SahlUi.isArabic(this)
        val useArNums = prefs.useArabicNumerals(this)
        val loc = resources.configuration.locales[0]
        val gregStr = NumeralFormatter.formatDigits(info.date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", loc)), useArNums)
        val hijriStr = HijriCalendarEngine.formatFull(info.date, prefs.hijriOffset, ar, useArNums)

        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(SahlUi.text(this, gregStr, 13f, p.ink, true))
        body.addView(SahlUi.text(this, hijriStr, 12f, p.green).apply {
            setPadding(0, SahlUi.dp(this@MainActivity, 2), 0, SahlUi.dp(this@MainActivity, 10))
        })

        val status = virtuousStatusText(info)
        if (status.isNotEmpty()) {
            val (bg, fg, stroke) = virtuousBadgeColors(info)
            body.addView(SahlUi.pill(this, status, bg, fg, stroke).apply {
                setPadding(SahlUi.dp(this@MainActivity, 12), SahlUi.dp(this@MainActivity, 5), SahlUi.dp(this@MainActivity, 12), SahlUi.dp(this@MainActivity, 5))
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(this@MainActivity, 12)
            })
        }

        info.tags.forEach { kind ->
            val accent = when {
                kind.isForbiddenFast -> p.gold
                kind.isObligatoryFast -> p.gold
                else -> p.green
            }
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                val pad = SahlUi.dp(this@MainActivity, 12)
                setPadding(pad, pad, pad, pad)
                background = SahlUi.shape(p.surfaceAlt, SahlUi.dp(this@MainActivity, 14), SahlUi.dp(this@MainActivity, 1), p.ring)
                layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                    bottomMargin = SahlUi.dp(this@MainActivity, 10)
                }
            }
            card.addView(SahlUi.text(this, getString(kind.titleRes), 14f, accent, true))
            card.addView(SahlUi.text(this, getString(kind.virtueRes), 13f, p.ink).apply {
                setPadding(0, SahlUi.dp(this@MainActivity, 6), 0, SahlUi.dp(this@MainActivity, 6))
                setLineSpacing(0f, 1.35f)
            })
            card.addView(SahlUi.text(this, getString(kind.sourceRes), 11f, p.muted, true))
            body.addView(card)
        }

        val dialogTitle = info.primaryTag?.let { getString(it.titleRes) } ?: getString(R.string.pref_virtuous_days)
        SahlUi.showDialog(
            this,
            p,
            dialogTitle,
            body,
            listOf(SahlUi.Action(getString(R.string.close), primary = true)),
        )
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

        val importRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, SahlUi.dp(this@MainActivity, 10), 0, 0)
        }
        importRow.addView(SahlUi.pill(this, getString(R.string.import_ics), p.greenSoft, p.green, p.green) {
            launchIcsImportPicker()
        })
        body.addView(importRow)

        SahlUi.showDialog(
            this,
            p,
            getString(R.string.filter_calendars),
            body,
            listOf(
                SahlUi.Action(getString(R.string.cancel)),
                SahlUi.Action(getString(R.string.done), primary = true) {
                    prefs.hiddenCalendarIds = hidden
                    refreshWidgets()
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
        body.addView(SahlUi.text(this, hijriStr, 12f, p.green).apply {
            setPadding(0, SahlUi.dp(this@MainActivity, 2), 0, SahlUi.dp(this@MainActivity, 8))
        })
        body.addView(SahlUi.text(this, formatEventTime(ev), 13f, p.muted))
        val freq = RruleCodec.freqOf(ev.rrule)
        if (freq != RecurrenceFreq.NONE) {
            body.addView(SahlUi.text(this, "${getString(R.string.field_repeat)}: ${getString(RruleCodec.labelRes(freq))}", 12f, p.gold, true).apply {
                setPadding(0, SahlUi.dp(this@MainActivity, 4), 0, 0)
            })
        }
        if (ev.location.isNotBlank()) {
            body.addView(SahlUi.text(this, ev.location, 13f, p.ink).apply {
                setPadding(0, SahlUi.dp(this@MainActivity, 8), 0, SahlUi.dp(this@MainActivity, 6))
            })
            body.addView(SahlUi.pill(this, getString(R.string.open_in_maps), p.greenSoft, p.green, p.green) {
                openLocationInMaps(ev.location)
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        }
        if (ev.description.isNotBlank()) {
            body.addView(SahlUi.text(this, ev.description, 13f, p.muted).apply {
                setPadding(0, SahlUi.dp(this@MainActivity, 8), 0, 0)
            })
        }
        if (ev.calendarName.isNotBlank()) {
            body.addView(SahlUi.text(this, ev.calendarName, 11f, ev.color, true).apply {
                setPadding(0, SahlUi.dp(this@MainActivity, 10), 0, SahlUi.dp(this@MainActivity, 6))
            })
        }
        // Share .ics + Copy summary row
        val shareRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = SahlUi.dp(this@MainActivity, 6)
            }
        }
        shareRow.addView(SahlUi.pill(this, getString(R.string.share_ics), p.surfaceAlt, p.ink, p.ring) {
            shareEventAsIcs(ev)
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            marginEnd = SahlUi.dp(this@MainActivity, 8)
        })
        shareRow.addView(SahlUi.pill(this, getString(R.string.copy), p.surfaceAlt, p.ink, p.ring) {
            val summary = buildString {
                append(ev.title.ifBlank { getString(R.string.app_name) })
                append("\n$dateStr ($hijriStr)")
                append("\n${formatEventTime(ev)}")
                if (ev.location.isNotBlank()) append("\n${ev.location}")
                if (ev.description.isNotBlank()) append("\n${ev.description}")
            }
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            cm?.setPrimaryClip(android.content.ClipData.newPlainText(ev.title, summary))
            Toast.makeText(this, R.string.event_copied, Toast.LENGTH_SHORT).show()
        })
        body.addView(shareRow)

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
                        refreshWidgets()
                    } else {
                        Toast.makeText(this, R.string.event_error, Toast.LENGTH_SHORT).show()
                    }
                },
            ),
        )
    }

    private fun openLocationInMaps(location: String) {
        val q = location.trim()
        if (q.isEmpty()) return
        val geoUri = Uri.parse("geo:0,0?q=${Uri.encode(q)}")
        val sahlMapsIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            setPackage(SAHL_MAPS_PKG)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(sahlMapsIntent)
            return
        } catch (_: ActivityNotFoundException) {
            // Fall through to generic geo: handler
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, geoUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.maps_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareEventAsIcs(ev: CalendarEvent) {
        val reminders = CalendarRepository.queryReminderMinutes(this, ev.id)
        val icsData = IcsCodec.fromCalendarEvent(ev, reminders)
        val uri = IcsCodec.writeTempShareFile(this, icsData)
        if (uri == null) {
            Toast.makeText(this, R.string.ics_share_failed, Toast.LENGTH_SHORT).show()
            return
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/calendar"
            putExtra(Intent.EXTRA_SUBJECT, ev.title)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            startActivity(Intent.createChooser(shareIntent, getString(R.string.share_ics)))
        }.onFailure {
            Toast.makeText(this, R.string.ics_share_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchIcsImportPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/calendar", "application/ics", "text/plain"))
        }
        runCatching {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_IMPORT_ICS)
        }.onFailure {
            Toast.makeText(this, R.string.ics_import_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val focusDateStr = intent.getStringExtra(EXTRA_FOCUS_DATE)
        if (!focusDateStr.isNullOrBlank()) {
            runCatching { LocalDate.parse(focusDateStr) }.getOrNull()?.let { d ->
                selectedDate = d
                currentMonth = YearMonth.from(d)
                reloadData()
            }
        }
        if (intent.action == Intent.ACTION_VIEW) {
            val uri = intent.data ?: return
            val scheme = uri.scheme?.lowercase()
            if (scheme == "content" || scheme == "file") {
                importIcsFromUri(uri)
            }
        }
    }

    private fun importIcsFromUri(uri: Uri) {
        val raw = runCatching {
            contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull()
        val parsed = raw?.let { IcsCodec.parseFirst(it) }
        if (parsed == null) {
            Toast.makeText(this, R.string.ics_import_failed, Toast.LENGTH_SHORT).show()
            return
        }
        if (!CalendarRepository.hasWritePermission(this)) {
            Toast.makeText(this, R.string.perm_write_needed, Toast.LENGTH_SHORT).show()
            requestCalendarPermissions()
            return
        }
        Toast.makeText(this, R.string.ics_imported_prompt, Toast.LENGTH_SHORT).show()
        val prefillDate = if (parsed.allDay) {
            Instant.ofEpochMilli(parsed.startMillis).atZone(ZoneOffset.UTC).toLocalDate()
        } else {
            Instant.ofEpochMilli(parsed.startMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        }
        showEventEditor(existing = null, defaultDate = prefillDate, imported = parsed)
    }

    private fun showEventEditor(existing: CalendarEvent?, defaultDate: LocalDate, imported: IcsEventData? = null) {
        val writableCals = calendars.filter { it.writable }
        if (writableCals.isEmpty()) {
            Toast.makeText(this, R.string.no_writable_calendar, Toast.LENGTH_SHORT).show()
            return
        }

        val zone = ZoneId.systemDefault()
        var chosenCalId = existing?.calendarId?.takeIf { id -> writableCals.any { it.id == id } } ?: writableCals.first().id
        var isAllDay = existing?.allDay ?: imported?.allDay ?: false
        var startDate = existing?.let { eventLocalDate(it) }
            ?: imported?.let {
                if (it.allDay) Instant.ofEpochMilli(it.startMillis).atZone(ZoneOffset.UTC).toLocalDate()
                else Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDate()
            }
            ?: defaultDate
        var startTime = existing?.takeIf { !it.allDay }?.let {
            Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalTime().withSecond(0).withNano(0)
        } ?: imported?.takeIf { !it.allDay }?.let {
            Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalTime().withSecond(0).withNano(0)
        } ?: LocalTime.of(9, 0)
        var endDate = existing?.let {
            if (it.allDay) Instant.ofEpochMilli(maxOf(it.endMillis - 86_400_000L, it.startMillis)).atZone(ZoneOffset.UTC).toLocalDate()
            else Instant.ofEpochMilli(it.endMillis).atZone(zone).toLocalDate()
        } ?: imported?.let {
            if (it.allDay) Instant.ofEpochMilli(maxOf(it.endMillis - 86_400_000L, it.startMillis)).atZone(ZoneOffset.UTC).toLocalDate()
            else Instant.ofEpochMilli(it.endMillis).atZone(zone).toLocalDate()
        } ?: defaultDate
        var endTime = existing?.takeIf { !it.allDay }?.let {
            Instant.ofEpochMilli(it.endMillis).atZone(zone).toLocalTime().withSecond(0).withNano(0)
        } ?: imported?.takeIf { !it.allDay }?.let {
            Instant.ofEpochMilli(it.endMillis).atZone(zone).toLocalTime().withSecond(0).withNano(0)
        } ?: startTime.plusHours(1)

        val selectedReminders = (
            existing?.let { CalendarRepository.queryReminderMinutes(this, it.id) }
                ?: imported?.reminderMinutes?.takeIf { it.isNotEmpty() }
                ?: listOf(prefs.defaultReminderMinutes).filter { it > 0 }
            ).toMutableSet()
        var chosenFreq = RruleCodec.freqOf(existing?.rrule ?: imported?.rrule)
        var chosenColor: Int? = existing?.color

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

        val titleEt = makeField(getString(R.string.event_title_hint), existing?.title ?: imported?.title.orEmpty())
        val locEt = makeField(getString(R.string.event_location_hint), existing?.location ?: imported?.location.orEmpty())
        val descEt = makeField(getString(R.string.event_notes_hint), existing?.description ?: imported?.description.orEmpty(), multiline = true)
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

        // Prayer conflict guard banner with 1-tap Before / After shift actions
        val arEditor = SahlUi.isArabic(this)
        val useArNumsEditor = prefs.useArabicNumerals(this)
        val dateDisplayFmt = DateTimeFormatter.ofPattern("d MMM yyyy", resources.configuration.locales[0])
        val timeFmt = DateTimeFormatter.ofPattern("HH:mm", resources.configuration.locales[0])
        var startDateValTv: TextView? = null
        var startTimeValTv: TextView? = null
        var endTimeValTv: TextView? = null

        val conflictCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            val pad = SahlUi.dp(this@MainActivity, 10)
            setPadding(pad, SahlUi.dp(this@MainActivity, 8), pad, SahlUi.dp(this@MainActivity, 8))
            background = SahlUi.shape(p.goldSoft, SahlUi.dp(this@MainActivity, 12), SahlUi.dp(this@MainActivity, 1), p.gold)
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(this@MainActivity, 10)
            }
        }
        val conflictTv = SahlUi.text(this, "", 12f, p.gold, true).apply {
            setPadding(0, 0, 0, SahlUi.dp(this@MainActivity, 6))
        }
        val shiftBtnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        var currentConflict: PrayerConflict? = null

        fun refreshDateAndTimeLabels() {
            startDateValTv?.text = fmtNum(startDate.format(dateDisplayFmt))
            startTimeValTv?.text = fmtNum(startTime.format(timeFmt))
            endTimeValTv?.text = fmtNum(endTime.format(timeFmt))
        }

        fun updatePrayerConflictHint() {
            if (isAllDay || prayers.isEmpty()) {
                currentConflict = null
                conflictCard.visibility = View.GONE
                return
            }
            val s = LocalDateTime.of(startDate, startTime).atZone(zone).toInstant().toEpochMilli()
            val eDate = if (endTime.isAfter(startTime)) startDate else startDate.plusDays(1)
            val e = LocalDateTime.of(eDate, endTime).atZone(zone).toInstant().toEpochMilli()
            val conflict = PrayerConflictGuard.findConflict(s, e, prayers, zone)
            currentConflict = conflict
            if (conflict != null) {
                conflictTv.text = PrayerConflictGuard.formatMessage(conflict, arEditor, useArNumsEditor, zone)
                conflictCard.visibility = View.VISIBLE
            } else {
                conflictCard.visibility = View.GONE
            }
        }

        fun applyShiftedSlot(newStartMs: Long, newEndMs: Long) {
            val sZdt = Instant.ofEpochMilli(newStartMs).atZone(zone)
            val eZdt = Instant.ofEpochMilli(newEndMs).atZone(zone)
            startDate = sZdt.toLocalDate()
            startTime = sZdt.toLocalTime().withSecond(0).withNano(0)
            endDate = eZdt.toLocalDate()
            endTime = eZdt.toLocalTime().withSecond(0).withNano(0)
            refreshDateAndTimeLabels()
            updatePrayerConflictHint()
            Toast.makeText(this, R.string.prayer_conflict_shifted, Toast.LENGTH_SHORT).show()
        }

        shiftBtnRow.addView(
            SahlUi.pill(this, getString(R.string.prayer_shift_before), p.surface, p.gold, p.gold) {
                currentConflict?.let { applyShiftedSlot(it.shiftBeforeStartMillis, it.shiftBeforeEndMillis) }
            }.apply {
                textSize = 11f
                setPadding(SahlUi.dp(this@MainActivity, 10), SahlUi.dp(this@MainActivity, 5), SahlUi.dp(this@MainActivity, 10), SahlUi.dp(this@MainActivity, 5))
            },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = SahlUi.dp(this@MainActivity, 6) },
        )
        shiftBtnRow.addView(
            SahlUi.pill(this, getString(R.string.prayer_shift_after), p.gold, SahlUi.BG_DARK, p.gold) {
                currentConflict?.let { applyShiftedSlot(it.shiftAfterStartMillis, it.shiftAfterEndMillis) }
            }.apply {
                textSize = 11f
                setPadding(SahlUi.dp(this@MainActivity, 10), SahlUi.dp(this@MainActivity, 5), SahlUi.dp(this@MainActivity, 10), SahlUi.dp(this@MainActivity, 5))
            },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f),
        )
        conflictCard.addView(conflictTv)
        conflictCard.addView(shiftBtnRow)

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
                bottomMargin = SahlUi.dp(this@MainActivity, 8)
            }
        }
        val allDaySwitch = SahlUi.SahlSwitch(this, p, isAllDay).apply {
            onToggle = { checked ->
                isAllDay = checked
                timeRow.visibility = if (checked) View.GONE else View.VISIBLE
                updatePrayerConflictHint()
            }
        }
        allDayRow.addView(allDaySwitch)
        body.addView(allDayRow)

        fun makeStepper(
            label: String,
            valueText: () -> String,
            onValView: (TextView) -> Unit,
            onMinus: () -> Unit,
            onPlus: () -> Unit,
        ): LinearLayout {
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
                val minus = SahlUi.pill(this@MainActivity, "−", Color.TRANSPARENT, p.green) {
                    onMinus(); valTv.text = valueText(); updatePrayerConflictHint()
                }
                valTv = SahlUi.text(this@MainActivity, valueText(), 13f, p.ink, true).apply { gravity = Gravity.CENTER }
                onValView(valTv)
                val plus = SahlUi.pill(this@MainActivity, "+", Color.TRANSPARENT, p.green) {
                    onPlus(); valTv.text = valueText(); updatePrayerConflictHint()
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
                { startDateValTv = it },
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
                { startTimeValTv = it },
                { startTime = startTime.minusMinutes(30) },
                { startTime = startTime.plusMinutes(30) },
            ),
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = SahlUi.dp(this@MainActivity, 6) },
        )
        timeRow.addView(
            makeStepper(
                getString(R.string.field_end),
                { fmtNum(endTime.format(timeFmt)) },
                { endTimeValTv = it },
                { endTime = endTime.minusMinutes(30) },
                { endTime = endTime.plusMinutes(30) },
            ),
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f),
        )
        body.addView(timeRow)
        body.addView(conflictCard)
        updatePrayerConflictHint()

        // Recurring RRULE chips
        body.addView(SahlUi.text(this, getString(R.string.field_repeat), 12f, p.muted, true).apply {
            setPadding(0, SahlUi.dp(this@MainActivity, 4), 0, SahlUi.dp(this@MainActivity, 6))
        })
        val repeatRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(this@MainActivity, 10)
            }
        }
        fun renderRepeatChips() {
            repeatRow.removeAllViews()
            RecurrenceFreq.values().forEachIndexed { idx, freq ->
                val active = freq == chosenFreq
                val pill = SahlUi.pill(
                    this,
                    getString(RruleCodec.labelRes(freq)),
                    if (active) p.green else p.surfaceAlt,
                    if (active) Color.WHITE else p.ink,
                    if (active) 0 else p.ring,
                ) {
                    chosenFreq = freq
                    renderRepeatChips()
                }
                pill.textSize = 10.5f
                pill.maxLines = 1
                pill.ellipsize = TextUtils.TruncateAt.END
                pill.setPadding(SahlUi.dp(this, 6), SahlUi.dp(this, 6), SahlUi.dp(this, 6), SahlUi.dp(this, 6))
                repeatRow.addView(pill, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = SahlUi.dp(this@MainActivity, 4)
                })
            }
        }
        renderRepeatChips()
        body.addView(repeatRow)

        // Multi-reminder picker chips (10m, 30m, 1h, 1d before)
        body.addView(SahlUi.text(this, getString(R.string.field_reminders), 12f, p.muted, true).apply {
            setPadding(0, SahlUi.dp(this@MainActivity, 2), 0, SahlUi.dp(this@MainActivity, 6))
        })
        val ar = SahlUi.isArabic(this)
        val remOptions = listOf(
            10 to fmtNum(if (ar) "10 د" else "10m"),
            30 to fmtNum(if (ar) "30 د" else "30m"),
            60 to fmtNum(if (ar) "1 س" else "1h"),
            1440 to fmtNum(if (ar) "1 ي" else "1d"),
        )
        val remRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(this@MainActivity, 10)
            }
        }
        fun renderRemChips() {
            remRow.removeAllViews()
            remOptions.forEachIndexed { idx, (mins, label) ->
                val active = mins in selectedReminders
                val pill = SahlUi.pill(
                    this,
                    label,
                    if (active) p.greenSoft else p.surfaceAlt,
                    if (active) p.green else p.ink,
                    if (active) p.green else p.ring,
                ) {
                    if (active) selectedReminders.remove(mins) else selectedReminders.add(mins)
                    renderRemChips()
                }
                remRow.addView(pill, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = SahlUi.dp(this@MainActivity, 6)
                })
            }
        }
        renderRemChips()
        body.addView(remRow)

        // Event color swatches
        body.addView(SahlUi.text(this, getString(R.string.field_color), 12f, p.muted, true).apply {
            setPadding(0, SahlUi.dp(this@MainActivity, 2), 0, SahlUi.dp(this@MainActivity, 6))
        })
        val swatchColors = listOf(
            SahlUi.EMERALD_LIGHT,
            SahlUi.GOLD,
            0xFF3A6CB5.toInt(),
            0xFFEF7B7B.toInt(),
            0xFF9C6ADE.toInt(),
            0xFFE7A15B.toInt(),
        )
        val colorRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                bottomMargin = SahlUi.dp(this@MainActivity, 4)
            }
        }
        fun renderColorSwatches() {
            colorRow.removeAllViews()
            swatchColors.forEach { col ->
                val active = chosenColor == col
                val size = SahlUi.dp(this, 30)
                val dot = View(this).apply {
                    background = SahlUi.oval(col, if (active) SahlUi.dp(this@MainActivity, 2) else 0, if (active) p.ink else Color.TRANSPARENT)
                    layoutParams = LinearLayout.LayoutParams(size, size).apply {
                        marginEnd = SahlUi.dp(this@MainActivity, 10)
                    }
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        chosenColor = if (active) null else col
                        renderColorSwatches()
                    }
                }
                colorRow.addView(dot)
            }
        }
        renderColorSwatches()
        body.addView(colorRow)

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
                    val rrule = RruleCodec.build(chosenFreq)
                    val reminders = selectedReminders.toList().sorted()
                    val ok = if (existing == null) {
                        CalendarRepository.insertEvent(
                            this, chosenCalId, title, descEt.text.toString(), locEt.text.toString(),
                            dtStart, dtEnd, isAllDay, reminders, rrule, chosenColor,
                        ) != null
                    } else {
                        CalendarRepository.updateEvent(
                            this, existing.id, chosenCalId, title, descEt.text.toString(), locEt.text.toString(),
                            dtStart, dtEnd, isAllDay, reminders, rrule, chosenColor,
                        )
                    }
                    if (ok) {
                        Toast.makeText(this, R.string.event_saved, Toast.LENGTH_SHORT).show()
                        selectedDate = startDate
                        currentMonth = YearMonth.from(startDate)
                        reloadData()
                        ReminderScheduler.rescheduleUpcoming(this)
                        refreshWidgets()
                        editorDialog?.dismiss()
                    } else {
                        Toast.makeText(this, R.string.event_error, Toast.LENGTH_SHORT).show()
                    }
                },
            ),
        )
    }

    companion object {
        const val EXTRA_FOCUS_DATE = "com.sahl.calendar.FOCUS_DATE"
        private const val REQ_CALENDAR_PERM = 401
        private const val REQ_IMPORT_ICS = 402
        private const val SAHL_MAPS_PKG = "com.sahl.maps"
    }
}
