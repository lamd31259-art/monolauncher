package com.example

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.data.AppRepository
import com.example.data.LauncherPrefs
import com.example.model.LauncherItem
import com.example.model.LauncherSettings
import com.example.ui.BatteryIndicatorView
import com.example.ui.UiStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var prefs: LauncherPrefs
    private lateinit var appRepo: AppRepository

    private lateinit var rootContainer: FrameLayout
    private lateinit var statusHeader: LinearLayout
    private lateinit var batteryView: BatteryIndicatorView
    private lateinit var clockText: TextView
    private lateinit var listContainer: LinearLayout
    private lateinit var scrollView: ScrollView

    private var currentSettings: LauncherSettings = LauncherSettings()
    private var currentItems: List<LauncherItem> = emptyList()

    private var statusReceiverRegistered = false

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> updateBatteryFromIntent(intent)
                Intent.ACTION_TIME_TICK,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED -> updateClock()
            }
        }
    }

    private data class EditDraft(
        val itemId: String?,
        var label: String,
        var packageName: String,
        var className: String
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = LauncherPrefs(this)
        appRepo = AppRepository(this)

        buildUi()
        refreshContent()
    }

    override fun onResume() {
        super.onResume()
        currentSettings = prefs.loadSettings()
        UiStyle.applySystemBars(this, currentSettings.fullscreenMode)
        UiStyle.applySafePadding(
            rootContainer,
            includeStatusBarWhenHidden = !currentSettings.fullscreenMode
        )
        registerStatusReceiver()
        updateClock()
        updateBatteryOnce()
        refreshContent()
    }

    override fun onPause() {
        super.onPause()
        unregisterStatusReceiver()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            UiStyle.applySystemBars(this, currentSettings.fullscreenMode)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Home launcher keeps user on home screen instead of exiting.
    }

    private fun buildUi() {
        val font = UiStyle.font(this)

        rootContainer = FrameLayout(this).apply {
            background = UiStyle.homeBackground(this@MainActivity)
            isLongClickable = true
            setOnLongClickListener {
                showLauncherMenuDialog()
                true
            }
        }

        val verticalWrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Top-right minimal battery + clock indicator matching reference photo.
        statusHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(
                UiStyle.dp(this@MainActivity, 24),
                UiStyle.dp(this@MainActivity, 14),
                UiStyle.dp(this@MainActivity, 22),
                UiStyle.dp(this@MainActivity, 8)
            )
        }

        batteryView = BatteryIndicatorView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                rightMargin = UiStyle.dp(this@MainActivity, 6)
            }
        }

        clockText = TextView(this).apply {
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(UiStyle.color(this@MainActivity, R.color.text_secondary))
            includeFontPadding = false
        }

        statusHeader.addView(batteryView)
        statusHeader.addView(clockText)
        verticalWrapper.addView(
            statusHeader,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        scrollView = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            setOnLongClickListener {
                showLauncherMenuDialog()
                true
            }
        }

        val scrollContent = FrameLayout(this).apply {
            setOnLongClickListener {
                showLauncherMenuDialog()
                true
            }
        }

        listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(
                UiStyle.dp(this@MainActivity, 44),
                UiStyle.dp(this@MainActivity, 16),
                UiStyle.dp(this@MainActivity, 28),
                UiStyle.dp(this@MainActivity, 16)
            )
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL
            )
            setOnLongClickListener {
                showLauncherMenuDialog()
                true
            }
        }

        scrollContent.addView(listContainer)
        scrollView.addView(
            scrollContent,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        verticalWrapper.addView(
            scrollView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        // Subtle, whisper-quiet footer links aligned with the text column.
        val footerBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(
                UiStyle.dp(this@MainActivity, 32),
                UiStyle.dp(this@MainActivity, 4),
                UiStyle.dp(this@MainActivity, 20),
                UiStyle.dp(this@MainActivity, 10)
            )
        }

        val appsLink = makeFooterLink(getString(R.string.action_apps)) {
            openAllApps()
        }
        val editLink = makeFooterLink(getString(R.string.action_edit)) {
            openSettings()
        }

        footerBar.addView(appsLink)
        footerBar.addView(editLink)

        verticalWrapper.addView(
            footerBar,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        rootContainer.addView(verticalWrapper)
        setContentView(rootContainer)
    }

    private fun makeFooterLink(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            typeface = UiStyle.font(this@MainActivity)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTextColor(UiStyle.color(this@MainActivity, R.color.text_muted))
            alpha = 0.72f
            gravity = Gravity.CENTER_VERTICAL
            minHeight = UiStyle.dp(this@MainActivity, 48)
            minWidth = UiStyle.dp(this@MainActivity, 48)
            setPadding(
                UiStyle.dp(this@MainActivity, 12),
                UiStyle.dp(this@MainActivity, 12),
                UiStyle.dp(this@MainActivity, 18),
                UiStyle.dp(this@MainActivity, 12)
            )
            background = UiStyle.subtlePressSelector(this@MainActivity, cornerRadiusDp = 4)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
    }

    private fun refreshContent() {
        currentSettings = prefs.loadSettings()
        currentItems = prefs.loadItems(appRepo)

        statusHeader.visibility = if (currentSettings.showStatusHeader) View.VISIBLE else View.GONE

        listContainer.removeAllViews()

        val widthDp = resources.displayMetrics.widthPixels / resources.displayMetrics.density
        val leftMarginDp = when {
            widthDp >= 600f -> 88
            widthDp >= 400f -> 48
            else -> 36
        }
        listContainer.setPadding(
            UiStyle.dp(this, leftMarginDp),
            UiStyle.dp(this, 16),
            UiStyle.dp(this, 24),
            UiStyle.dp(this, 16)
        )

        if (currentItems.isEmpty()) {
            val emptyView = TextView(this).apply {
                text = getString(R.string.empty_shortcuts)
                typeface = UiStyle.font(this@MainActivity)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setTextColor(UiStyle.color(this@MainActivity, R.color.text_secondary))
                minHeight = UiStyle.dp(this@MainActivity, 56)
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    showEditDialog(EditDraft(itemId = null, label = "", packageName = "", className = ""))
                }
            }
            listContainer.addView(emptyView)
            return
        }

        val itemTextSp = currentSettings.textSize.itemSp
        val vPad = UiStyle.dp(this, currentSettings.spacing.verticalPaddingDp)

        for (item in currentItems) {
            val row = TextView(this).apply {
                text = formatLabel(item.label)
                typeface = UiStyle.font(this@MainActivity)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, itemTextSp)
                setTextColor(UiStyle.color(this@MainActivity, R.color.text_primary))
                includeFontPadding = false
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                minHeight = UiStyle.dp(this@MainActivity, 48)
                setPadding(
                    UiStyle.dp(this@MainActivity, 4),
                    vPad,
                    UiStyle.dp(this@MainActivity, 16),
                    vPad
                )
                isClickable = true
                isFocusable = true

                // Ultra-clean alpha cue if not linked yet (keeps pure text look).
                val baseAlpha = if (item.isLinked) 1.0f else 0.78f
                alpha = baseAlpha

                setOnTouchListener { v, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            v.animate()
                                .alpha(0.45f)
                                .translationX(UiStyle.dpF(this@MainActivity, 6f))
                                .setDuration(90)
                                .start()
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            v.animate()
                                .alpha(baseAlpha)
                                .translationX(0f)
                                .setDuration(160)
                                .start()
                        }
                    }
                    false
                }

                setOnClickListener { handleItemTap(item) }
                setOnLongClickListener {
                    showItemMenuDialog(item)
                    true
                }
            }

            listContainer.addView(
                row,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    private fun handleItemTap(item: LauncherItem) {
        if (!item.isLinked || !appRepo.isItemAvailable(item)) {
            openAppPickerForItem(item)
            return
        }

        val launched = appRepo.launchItem(item)
        if (launched) {
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        } else {
            Toast.makeText(
                this,
                getString(R.string.toast_launch_failed, formatLabel(item.label)),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun showItemMenuDialog(item: LauncherItem) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, UiStyle.dp(this@MainActivity, 14), 0, UiStyle.dp(this@MainActivity, 8))
        }

        val header = TextView(this).apply {
            text = formatLabel(item.label)
            typeface = UiStyle.font(this@MainActivity)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
            setTextColor(UiStyle.color(this@MainActivity, R.color.text_primary))
            setPadding(
                UiStyle.dp(this@MainActivity, 20),
                UiStyle.dp(this@MainActivity, 6),
                UiStyle.dp(this@MainActivity, 20),
                UiStyle.dp(this@MainActivity, 2)
            )
        }
        val subtitle = TextView(this).apply {
            val linkedLabel = when {
                !item.isLinked -> getString(R.string.label_not_linked)
                else -> appRepo.getAppLabel(item.packageName, item.className)
                    ?: getString(R.string.label_app_missing)
            }
            text = linkedLabel
            typeface = UiStyle.font(this@MainActivity)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(UiStyle.color(this@MainActivity, R.color.text_secondary))
            setPadding(
                UiStyle.dp(this@MainActivity, 20),
                0,
                UiStyle.dp(this@MainActivity, 20),
                UiStyle.dp(this@MainActivity, 12)
            )
        }

        content.addView(header)
        content.addView(subtitle)
        content.addView(UiStyle.makeDivider(this, marginHorizontalDp = 20))

        val dialog = UiStyle.createDarkDialog(this, content)
        val index = currentItems.indexOfFirst { it.id == item.id }

        content.addView(UiStyle.makeActionText(this, getString(R.string.action_change_app), textSizeSp = 16.5f).apply {
            setOnClickListener {
                dialog.dismiss()
                openAppPickerForItem(item)
            }
        })

        content.addView(UiStyle.makeActionText(this, getString(R.string.action_edit_name_app), textSizeSp = 16.5f).apply {
            setOnClickListener {
                dialog.dismiss()
                showEditDialog(
                    EditDraft(
                        itemId = item.id,
                        label = item.label,
                        packageName = item.packageName,
                        className = item.className
                    )
                )
            }
        })

        if (index > 0) {
            content.addView(UiStyle.makeActionText(this, getString(R.string.action_move_up), textSizeSp = 16.5f).apply {
                setOnClickListener {
                    dialog.dismiss()
                    prefs.moveItem(item.id, -1, appRepo)
                    refreshContent()
                }
            })
        }

        if (index in 0 until currentItems.lastIndex) {
            content.addView(UiStyle.makeActionText(this, getString(R.string.action_move_down), textSizeSp = 16.5f).apply {
                setOnClickListener {
                    dialog.dismiss()
                    prefs.moveItem(item.id, +1, appRepo)
                    refreshContent()
                }
            })
        }

        content.addView(UiStyle.makeActionText(this, getString(R.string.action_delete), colorRes = R.color.danger_soft, textSizeSp = 16.5f).apply {
            setOnClickListener {
                dialog.dismiss()
                prefs.deleteItem(item.id, appRepo)
                refreshContent()
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.toast_deleted, formatLabel(item.label)),
                    Toast.LENGTH_SHORT
                ).show()
            }
        })

        content.addView(UiStyle.makeDivider(this, marginHorizontalDp = 20))

        content.addView(UiStyle.makeActionText(this, getString(R.string.all_apps_title), colorRes = R.color.text_secondary, textSizeSp = 15.5f).apply {
            setOnClickListener {
                dialog.dismiss()
                openAllApps()
            }
        })

        content.addView(UiStyle.makeActionText(this, getString(R.string.action_settings), colorRes = R.color.text_secondary, textSizeSp = 15.5f).apply {
            setOnClickListener {
                dialog.dismiss()
                openSettings()
            }
        })

        dialog.show()
    }

    private fun showLauncherMenuDialog() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, UiStyle.dp(this@MainActivity, 10), 0, UiStyle.dp(this@MainActivity, 8))
        }
        val dialog = UiStyle.createDarkDialog(this, content)

        content.addView(UiStyle.makeActionText(this, getString(R.string.action_add_shortcut), textSizeSp = 17f).apply {
            setOnClickListener {
                dialog.dismiss()
                showEditDialog(EditDraft(itemId = null, label = "", packageName = "", className = ""))
            }
        })
        content.addView(UiStyle.makeActionText(this, getString(R.string.all_apps_title), textSizeSp = 17f).apply {
            setOnClickListener {
                dialog.dismiss()
                openAllApps()
            }
        })
        content.addView(UiStyle.makeActionText(this, getString(R.string.settings_title), textSizeSp = 17f).apply {
            setOnClickListener {
                dialog.dismiss()
                openSettings()
            }
        })

        dialog.show()
    }

    private fun showEditDialog(draft: EditDraft) {
        val font = UiStyle.font(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                UiStyle.dp(this@MainActivity, 20),
                UiStyle.dp(this@MainActivity, 18),
                UiStyle.dp(this@MainActivity, 20),
                UiStyle.dp(this@MainActivity, 12)
            )
        }

        val title = TextView(this).apply {
            text = if (draft.itemId == null) {
                getString(R.string.dialog_new_shortcut)
            } else {
                getString(R.string.dialog_edit_shortcut)
            }
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTextColor(UiStyle.color(this@MainActivity, R.color.text_primary))
            setPadding(0, 0, 0, UiStyle.dp(this@MainActivity, 14))
        }

        val nameLabel = TextView(this).apply {
            text = getString(R.string.label_display_name)
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(UiStyle.color(this@MainActivity, R.color.text_secondary))
        }

        val nameInput = EditText(this).apply {
            setText(draft.label)
            hint = getString(R.string.hint_shortcut_name)
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setTextColor(UiStyle.color(this@MainActivity, R.color.text_primary))
            setHintTextColor(UiStyle.color(this@MainActivity, R.color.text_muted))
            setSingleLine(true)
            minHeight = UiStyle.dp(this@MainActivity, 48)
            background = UiStyle.roundedSurface(
                fillColor = UiStyle.color(this@MainActivity, R.color.surface_elevated),
                radiusPx = UiStyle.dpF(this@MainActivity, 6f),
                strokeColor = UiStyle.color(this@MainActivity, R.color.divider_subtle),
                strokeWidthPx = maxOf(1, UiStyle.dp(this@MainActivity, 1))
            )
            setPadding(
                UiStyle.dp(this@MainActivity, 12),
                UiStyle.dp(this@MainActivity, 10),
                UiStyle.dp(this@MainActivity, 12),
                UiStyle.dp(this@MainActivity, 10)
            )
        }

        val appLabel = TextView(this).apply {
            text = getString(R.string.label_linked_app)
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(UiStyle.color(this@MainActivity, R.color.text_secondary))
            setPadding(0, UiStyle.dp(this@MainActivity, 14), 0, UiStyle.dp(this@MainActivity, 4))
        }

        val dialog = UiStyle.createDarkDialog(this, content)

        val currentAppName = if (draft.packageName.isNotEmpty()) {
            appRepo.getAppLabel(draft.packageName, draft.className) ?: draft.packageName
        } else {
            getString(R.string.action_choose_app)
        }

        val pickAppButton = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = UiStyle.dp(this@MainActivity, 48)
            background = UiStyle.roundedSurface(
                fillColor = UiStyle.color(this@MainActivity, R.color.surface_elevated),
                radiusPx = UiStyle.dpF(this@MainActivity, 6f),
                strokeColor = UiStyle.color(this@MainActivity, R.color.divider_subtle),
                strokeWidthPx = maxOf(1, UiStyle.dp(this@MainActivity, 1))
            )
            setPadding(
                UiStyle.dp(this@MainActivity, 12),
                UiStyle.dp(this@MainActivity, 10),
                UiStyle.dp(this@MainActivity, 12),
                UiStyle.dp(this@MainActivity, 10)
            )
            isClickable = true
            isFocusable = true

            addView(
                TextView(this@MainActivity).apply {
                    text = currentAppName
                    typeface = font
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    setTextColor(
                        UiStyle.color(
                            this@MainActivity,
                            if (draft.packageName.isNotEmpty()) R.color.text_primary else R.color.text_secondary
                        )
                    )
                    setSingleLine(true)
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )

            addView(
                TextView(this@MainActivity).apply {
                    text = getString(R.string.action_change_short)
                    typeface = font
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    setTextColor(UiStyle.color(this@MainActivity, R.color.accent_soft))
                    setPadding(UiStyle.dp(this@MainActivity, 8), 0, 0, 0)
                }
            )

            setOnClickListener {
                val entered = nameInput.text?.toString()?.trim().orEmpty()
                dialog.dismiss()
                if (draft.itemId != null) {
                    val labelToKeep = entered.ifEmpty { draft.label }
                    prefs.updateItem(
                        LauncherItem(
                            id = draft.itemId,
                            label = labelToKeep,
                            packageName = draft.packageName,
                            className = draft.className
                        ),
                        appRepo
                    )
                    openAppPickerForItem(
                        LauncherItem(
                            id = draft.itemId,
                            label = labelToKeep,
                            packageName = draft.packageName,
                            className = draft.className
                        )
                    )
                } else {
                    val intent = Intent(this@MainActivity, AppListActivity::class.java).apply {
                        putExtra(AppListActivity.EXTRA_MODE, AppListActivity.MODE_PICK)
                        putExtra(AppListActivity.EXTRA_TITLE, getString(R.string.pick_app_title))
                        putExtra(AppListActivity.EXTRA_CREATE_NEW, true)
                        putExtra(AppListActivity.EXTRA_NEW_LABEL, entered)
                    }
                    startActivity(intent)
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                }
            }
        }

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, UiStyle.dp(this@MainActivity, 16), 0, 0)
        }

        val cancelBtn = UiStyle.makeActionText(
            this,
            getString(R.string.action_cancel),
            colorRes = R.color.text_secondary,
            textSizeSp = 15.5f,
            leftPaddingDp = 16,
            rightPaddingDp = 16,
            verticalPaddingDp = 10
        ).apply {
            setOnClickListener { dialog.dismiss() }
        }

        val saveBtn = UiStyle.makeActionText(
            this,
            getString(R.string.action_save),
            colorRes = R.color.text_primary,
            textSizeSp = 15.5f,
            leftPaddingDp = 16,
            rightPaddingDp = 16,
            verticalPaddingDp = 10
        ).apply {
            setOnClickListener {
                val entered = nameInput.text?.toString()?.trim().orEmpty()
                if (entered.isEmpty()) {
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.toast_enter_name),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setOnClickListener
                }
                if (draft.itemId == null) {
                    prefs.addItem(entered, draft.packageName, draft.className, appRepo)
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.toast_added, formatLabel(entered)),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    prefs.updateItem(
                        LauncherItem(
                            id = draft.itemId,
                            label = entered,
                            packageName = draft.packageName,
                            className = draft.className
                        ),
                        appRepo
                    )
                }
                dialog.dismiss()
                refreshContent()
            }
        }

        buttonRow.addView(cancelBtn)
        buttonRow.addView(saveBtn)

        content.addView(title)
        content.addView(nameLabel)
        content.addView(
            nameInput,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiStyle.dp(this@MainActivity, 4)
            }
        )
        content.addView(appLabel)
        content.addView(
            pickAppButton,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        if (draft.itemId != null && draft.packageName.isNotEmpty()) {
            val unlinkBtn = UiStyle.makeActionText(
                this,
                getString(R.string.action_clear_link),
                colorRes = R.color.text_muted,
                textSizeSp = 13.5f,
                leftPaddingDp = 2,
                rightPaddingDp = 12,
                verticalPaddingDp = 6
            ).apply {
                setOnClickListener {
                    val labelToKeep = nameInput.text?.toString()?.trim().orEmpty().ifEmpty { draft.label }
                    prefs.updateItem(
                        LauncherItem(id = draft.itemId, label = labelToKeep, packageName = "", className = ""),
                        appRepo
                    )
                    dialog.dismiss()
                    refreshContent()
                }
            }
            content.addView(unlinkBtn)
        }
        content.addView(buttonRow)

        dialog.show()
    }

    private fun openAppPickerForItem(item: LauncherItem) {
        val intent = Intent(this, AppListActivity::class.java).apply {
            putExtra(AppListActivity.EXTRA_MODE, AppListActivity.MODE_PICK)
            putExtra(AppListActivity.EXTRA_TITLE, formatLabel(item.label))
            putExtra(AppListActivity.EXTRA_TARGET_ITEM_ID, item.id)
            putExtra(AppListActivity.EXTRA_CURRENT_PACKAGE, item.packageName)
            putExtra(AppListActivity.EXTRA_CURRENT_CLASS, item.className)
        }
        startActivity(intent)
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    private fun openAllApps() {
        startActivity(Intent(this, AppListActivity::class.java))
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    private fun openSettings() {
        startActivity(Intent(this, ManageActivity::class.java))
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    private fun formatLabel(raw: String): String {
        return if (currentSettings.forceLowercase) {
            raw.lowercase(Locale.getDefault())
        } else {
            raw
        }
    }

    private fun updateClock() {
        val pattern = if (DateFormat.is24HourFormat(this)) "H:mm" else "h:mm"
        clockText.text = SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
    }

    private fun updateBatteryOnce() {
        val intent = try {
            registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Exception) {
            null
        }
        if (intent != null) {
            updateBatteryFromIntent(intent)
        }
    }

    private fun updateBatteryFromIntent(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val percent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).toInt()
        } else {
            100
        }
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        batteryView.setBattery(percent, charging)
        batteryView.contentDescription = if (charging) {
            getString(R.string.cd_battery_charging, percent)
        } else {
            getString(R.string.cd_battery, percent)
        }
    }

    private fun registerStatusReceiver() {
        if (statusReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(statusReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(statusReceiver, filter)
        }
        statusReceiverRegistered = true
    }

    private fun unregisterStatusReceiver() {
        if (!statusReceiverRegistered) return
        try {
            unregisterReceiver(statusReceiver)
        } catch (_: Exception) {
            // Ignore if already unregistered.
        }
        statusReceiverRegistered = false
    }
}
