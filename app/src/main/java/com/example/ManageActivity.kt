package com.example

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.data.AppRepository
import com.example.data.LauncherPrefs
import com.example.model.LauncherItem
import com.example.model.LauncherSettings
import com.example.model.SpacingPreset
import com.example.model.TextSizePreset
import com.example.ui.UiStyle
import java.util.Locale

class ManageActivity : Activity() {

    private lateinit var prefs: LauncherPrefs
    private lateinit var appRepo: AppRepository

    private lateinit var rootContainer: LinearLayout
    private lateinit var bodyContainer: LinearLayout

    private var pendingDraft: ShortcutDraft? = null

    private data class ShortcutDraft(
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
        renderContent()
    }

    override fun onResume() {
        super.onResume()
        UiStyle.applySystemBars(this, fullscreen = false)
        UiStyle.applySafePadding(rootContainer, includeStatusBarWhenHidden = true)
        renderContent()
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_PICK_APP || resultCode != RESULT_OK || data == null) return
        val draft = pendingDraft ?: return
        val pkg = data.getStringExtra(AppListActivity.EXTRA_RESULT_PACKAGE).orEmpty()
        val cls = data.getStringExtra(AppListActivity.EXTRA_RESULT_CLASS).orEmpty()
        val label = data.getStringExtra(AppListActivity.EXTRA_RESULT_LABEL).orEmpty()
        if (pkg.isEmpty()) return

        draft.packageName = pkg
        draft.className = cls
        if (draft.label.isBlank() && label.isNotEmpty()) {
            draft.label = label.lowercase(Locale.getDefault())
        }
        pendingDraft = null
        showShortcutEditor(draft)
    }

    private fun buildUi() {
        val font = UiStyle.font(this)

        rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(UiStyle.color(this@ManageActivity, R.color.bg_base))
        }

        // Top header bar
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                UiStyle.dp(this@ManageActivity, 4),
                UiStyle.dp(this@ManageActivity, 8),
                UiStyle.dp(this@ManageActivity, 12),
                UiStyle.dp(this@ManageActivity, 4)
            )
        }

        val backBtn = TextView(this).apply {
            text = "‹"
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            setTextColor(UiStyle.color(this@ManageActivity, R.color.text_primary))
            gravity = Gravity.CENTER
            minWidth = UiStyle.dp(this@ManageActivity, 48)
            minHeight = UiStyle.dp(this@ManageActivity, 48)
            contentDescription = getString(R.string.cd_back)
            background = UiStyle.subtlePressSelector(this@ManageActivity, cornerRadiusDp = 6)
            isClickable = true
            isFocusable = true
            setOnClickListener { finish() }
        }

        val titleView = TextView(this).apply {
            text = getString(R.string.settings_title)
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTextColor(UiStyle.color(this@ManageActivity, R.color.text_primary))
            setPadding(UiStyle.dp(this@ManageActivity, 4), 0, 0, 0)
        }

        val doneBtn = UiStyle.makeActionText(
            this,
            getString(R.string.action_done),
            colorRes = R.color.text_secondary,
            textSizeSp = 15f,
            leftPaddingDp = 14,
            rightPaddingDp = 14,
            verticalPaddingDp = 10
        ).apply {
            setOnClickListener { finish() }
        }

        header.addView(backBtn)
        header.addView(
            titleView,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        header.addView(doneBtn)

        rootContainer.addView(header)

        val scrollView = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }

        bodyContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, UiStyle.dp(this@ManageActivity, 4), 0, UiStyle.dp(this@ManageActivity, 28))
        }

        scrollView.addView(
            bodyContainer,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        rootContainer.addView(
            scrollView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        setContentView(rootContainer)
    }

    private fun renderContent() {
        val items = prefs.loadItems(appRepo)
        val settings = prefs.loadSettings()
        bodyContainer.removeAllViews()

        // --- Section: home shortcuts ---
        bodyContainer.addView(makeSectionTitle(getString(R.string.label_shortcuts_section)))

        if (items.isEmpty()) {
            val empty = TextView(this).apply {
                text = getString(R.string.empty_shortcuts)
                typeface = UiStyle.font(this@ManageActivity)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTextColor(UiStyle.color(this@ManageActivity, R.color.text_muted))
                setPadding(
                    UiStyle.dp(this@ManageActivity, 20),
                    UiStyle.dp(this@ManageActivity, 14),
                    UiStyle.dp(this@ManageActivity, 20),
                    UiStyle.dp(this@ManageActivity, 14)
                )
            }
            bodyContainer.addView(empty)
        } else {
            items.forEachIndexed { index, item ->
                bodyContainer.addView(makeShortcutRow(item, index, items.size))
            }
        }

        val addBtn = UiStyle.makeActionText(
            this,
            getString(R.string.action_add_shortcut),
            colorRes = R.color.accent_soft,
            textSizeSp = 16f,
            leftPaddingDp = 20,
            rightPaddingDp = 20,
            verticalPaddingDp = 14
        ).apply {
            setOnClickListener {
                showShortcutEditor(
                    ShortcutDraft(itemId = null, label = "", packageName = "", className = "")
                )
            }
        }
        bodyContainer.addView(addBtn)

        bodyContainer.addView(UiStyle.makeDivider(this, marginHorizontalDp = 20))

        // --- Section: appearance ---
        bodyContainer.addView(makeSectionTitle(getString(R.string.label_appearance_section)))

        bodyContainer.addView(
            makeToggleRow(
                label = getString(R.string.pref_lowercase),
                enabled = settings.forceLowercase
            ) {
                prefs.saveSettings(settings.copy(forceLowercase = !settings.forceLowercase))
                renderContent()
            }
        )

        bodyContainer.addView(
            makeToggleRow(
                label = getString(R.string.pref_status_header),
                enabled = settings.showStatusHeader
            ) {
                prefs.saveSettings(settings.copy(showStatusHeader = !settings.showStatusHeader))
                renderContent()
            }
        )

        bodyContainer.addView(
            makeToggleRow(
                label = getString(R.string.pref_fullscreen),
                enabled = settings.fullscreenMode
            ) {
                prefs.saveSettings(settings.copy(fullscreenMode = !settings.fullscreenMode))
                renderContent()
            }
        )

        bodyContainer.addView(
            makeCycleRow(
                label = getString(R.string.pref_text_size),
                options = listOf(
                    TextSizePreset.SMALL to getString(R.string.size_small),
                    TextSizePreset.MEDIUM to getString(R.string.size_medium),
                    TextSizePreset.LARGE to getString(R.string.size_large)
                ),
                selected = settings.textSize
            ) { next ->
                prefs.saveSettings(settings.copy(textSize = next))
                renderContent()
            }
        )

        bodyContainer.addView(
            makeCycleRow(
                label = getString(R.string.pref_item_spacing),
                options = listOf(
                    SpacingPreset.COMPACT to getString(R.string.spacing_compact),
                    SpacingPreset.NORMAL to getString(R.string.spacing_normal),
                    SpacingPreset.SPACIOUS to getString(R.string.spacing_spacious)
                ),
                selected = settings.spacing
            ) { next ->
                prefs.saveSettings(settings.copy(spacing = next))
                renderContent()
            }
        )

        bodyContainer.addView(UiStyle.makeDivider(this, marginHorizontalDp = 20))

        // --- Section: launcher ---
        bodyContainer.addView(makeSectionTitle(getString(R.string.label_system_section)))

        bodyContainer.addView(
            UiStyle.makeActionText(
                this,
                getString(R.string.action_set_default_home),
                colorRes = R.color.text_primary,
                textSizeSp = 16f
            ).apply {
                setOnClickListener { openHomeSettingsChooser() }
            }
        )

        bodyContainer.addView(
            UiStyle.makeActionText(
                this,
                getString(R.string.action_reset_defaults),
                colorRes = R.color.danger_soft,
                textSizeSp = 16f
            ).apply {
                setOnClickListener { showResetConfirmDialog() }
            }
        )
    }

    private fun makeSectionTitle(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            typeface = UiStyle.font(this@ManageActivity)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(UiStyle.color(this@ManageActivity, R.color.text_muted))
            setPadding(
                UiStyle.dp(this@ManageActivity, 20),
                UiStyle.dp(this@ManageActivity, 18),
                UiStyle.dp(this@ManageActivity, 20),
                UiStyle.dp(this@ManageActivity, 6)
            )
        }
    }

    private fun makeShortcutRow(item: LauncherItem, index: Int, total: Int): View {
        val font = UiStyle.font(this)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = UiStyle.dp(this@ManageActivity, 56)
            setPadding(
                UiStyle.dp(this@ManageActivity, 20),
                UiStyle.dp(this@ManageActivity, 4),
                UiStyle.dp(this@ManageActivity, 6),
                UiStyle.dp(this@ManageActivity, 4)
            )
            background = UiStyle.subtlePressSelector(this@ManageActivity, cornerRadiusDp = 0)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                showShortcutEditor(
                    ShortcutDraft(
                        itemId = item.id,
                        label = item.label,
                        packageName = item.packageName,
                        className = item.className
                    )
                )
            }
        }

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(0, UiStyle.dp(this@ManageActivity, 6), UiStyle.dp(this@ManageActivity, 8), UiStyle.dp(this@ManageActivity, 6))
        }

        val titleView = TextView(this).apply {
            text = item.label
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setTextColor(UiStyle.color(this@ManageActivity, R.color.text_primary))
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
        }

        val subtitleText = when {
            !item.isLinked -> getString(R.string.label_not_linked)
            else -> appRepo.getAppLabel(item.packageName, item.className)
                ?: getString(R.string.label_app_missing)
        }

        val subtitleView = TextView(this).apply {
            text = subtitleText
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(
                UiStyle.color(
                    this@ManageActivity,
                    if (item.isLinked) R.color.text_secondary else R.color.text_muted
                )
            )
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
        }

        textCol.addView(titleView)
        textCol.addView(subtitleView)
        row.addView(textCol)

        val upBtn = makeIconAction("↑", getString(R.string.cd_move_up, item.label), enabled = index > 0) {
            prefs.moveItem(item.id, -1, appRepo)
            renderContent()
        }
        val downBtn = makeIconAction("↓", getString(R.string.cd_move_down, item.label), enabled = index < total - 1) {
            prefs.moveItem(item.id, +1, appRepo)
            renderContent()
        }
        val delBtn = makeIconAction("×", getString(R.string.cd_delete_item, item.label), enabled = true, isDanger = true) {
            showDeleteConfirmDialog(item)
        }

        row.addView(upBtn)
        row.addView(downBtn)
        row.addView(delBtn)
        return row
    }

    private fun makeIconAction(
        glyph: String,
        desc: String,
        enabled: Boolean,
        isDanger: Boolean = false,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = glyph
            typeface = UiStyle.font(this@ManageActivity)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (glyph == "×") 20f else 17f)
            val colorRes = when {
                !enabled -> R.color.divider_subtle
                isDanger -> R.color.danger_soft
                else -> R.color.text_secondary
            }
            setTextColor(UiStyle.color(this@ManageActivity, colorRes))
            gravity = Gravity.CENTER
            minWidth = UiStyle.dp(this@ManageActivity, 48)
            minHeight = UiStyle.dp(this@ManageActivity, 48)
            contentDescription = desc
            background = if (enabled) UiStyle.subtlePressSelector(this@ManageActivity, cornerRadiusDp = 6) else null
            isEnabled = enabled
            isClickable = enabled
            isFocusable = enabled
            if (enabled) {
                setOnClickListener { onClick() }
            }
        }
    }

    private fun makeToggleRow(label: String, enabled: Boolean, onToggle: () -> Unit): View {
        val font = UiStyle.font(this)
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = UiStyle.dp(this@ManageActivity, 52)
            setPadding(
                UiStyle.dp(this@ManageActivity, 20),
                UiStyle.dp(this@ManageActivity, 8),
                UiStyle.dp(this@ManageActivity, 20),
                UiStyle.dp(this@ManageActivity, 8)
            )
            background = UiStyle.subtlePressSelector(this@ManageActivity, cornerRadiusDp = 0)
            isClickable = true
            isFocusable = true
            setOnClickListener { onToggle() }

            addView(
                TextView(this@ManageActivity).apply {
                    text = label
                    typeface = font
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    setTextColor(UiStyle.color(this@ManageActivity, R.color.text_primary))
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )

            addView(
                TextView(this@ManageActivity).apply {
                    text = if (enabled) "on" else "off"
                    typeface = font
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setTextColor(
                        UiStyle.color(
                            this@ManageActivity,
                            if (enabled) R.color.text_primary else R.color.text_muted
                        )
                    )
                    setPadding(UiStyle.dp(this@ManageActivity, 12), 0, 0, 0)
                }
            )
        }
    }

    private fun <T> makeCycleRow(
        label: String,
        options: List<Pair<T, String>>,
        selected: T,
        onSelect: (T) -> Unit
    ): View {
        val font = UiStyle.font(this)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = UiStyle.dp(this@ManageActivity, 52)
            setPadding(
                UiStyle.dp(this@ManageActivity, 20),
                UiStyle.dp(this@ManageActivity, 6),
                UiStyle.dp(this@ManageActivity, 12),
                UiStyle.dp(this@ManageActivity, 6)
            )
        }

        row.addView(
            TextView(this).apply {
                text = label
                typeface = font
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setTextColor(UiStyle.color(this@ManageActivity, R.color.text_primary))
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )

        for ((value, text) in options) {
            val isSelected = value == selected
            row.addView(
                TextView(this).apply {
                    this.text = text
                    typeface = font
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    setTextColor(
                        UiStyle.color(
                            this@ManageActivity,
                            if (isSelected) R.color.text_primary else R.color.text_muted
                        )
                    )
                    gravity = Gravity.CENTER
                    minWidth = UiStyle.dp(this@ManageActivity, 48)
                    minHeight = UiStyle.dp(this@ManageActivity, 48)
                    setPadding(
                        UiStyle.dp(this@ManageActivity, 10),
                        UiStyle.dp(this@ManageActivity, 8),
                        UiStyle.dp(this@ManageActivity, 10),
                        UiStyle.dp(this@ManageActivity, 8)
                    )
                    background = if (isSelected) {
                        UiStyle.roundedSurface(
                            fillColor = UiStyle.color(this@ManageActivity, R.color.surface_elevated),
                            radiusPx = UiStyle.dpF(this@ManageActivity, 6f),
                            strokeColor = UiStyle.color(this@ManageActivity, R.color.divider_subtle),
                            strokeWidthPx = maxOf(1, UiStyle.dp(this@ManageActivity, 1))
                        )
                    } else {
                        UiStyle.subtlePressSelector(this@ManageActivity, cornerRadiusDp = 6)
                    }
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { onSelect(value) }
                }
            )
        }

        return row
    }

    private fun showShortcutEditor(draft: ShortcutDraft) {
        val font = UiStyle.font(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                UiStyle.dp(this@ManageActivity, 20),
                UiStyle.dp(this@ManageActivity, 18),
                UiStyle.dp(this@ManageActivity, 20),
                UiStyle.dp(this@ManageActivity, 12)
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
            setTextColor(UiStyle.color(this@ManageActivity, R.color.text_primary))
            setPadding(0, 0, 0, UiStyle.dp(this@ManageActivity, 14))
        }

        val nameLabel = TextView(this).apply {
            text = getString(R.string.label_display_name)
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(UiStyle.color(this@ManageActivity, R.color.text_secondary))
        }

        val nameInput = EditText(this).apply {
            setText(draft.label)
            hint = getString(R.string.hint_shortcut_name)
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setTextColor(UiStyle.color(this@ManageActivity, R.color.text_primary))
            setHintTextColor(UiStyle.color(this@ManageActivity, R.color.text_muted))
            setSingleLine(true)
            minHeight = UiStyle.dp(this@ManageActivity, 48)
            background = UiStyle.roundedSurface(
                fillColor = UiStyle.color(this@ManageActivity, R.color.surface_elevated),
                radiusPx = UiStyle.dpF(this@ManageActivity, 6f),
                strokeColor = UiStyle.color(this@ManageActivity, R.color.divider_subtle),
                strokeWidthPx = maxOf(1, UiStyle.dp(this@ManageActivity, 1))
            )
            setPadding(
                UiStyle.dp(this@ManageActivity, 12),
                UiStyle.dp(this@ManageActivity, 10),
                UiStyle.dp(this@ManageActivity, 12),
                UiStyle.dp(this@ManageActivity, 10)
            )
        }

        val appLabel = TextView(this).apply {
            text = getString(R.string.label_linked_app)
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTextColor(UiStyle.color(this@ManageActivity, R.color.text_secondary))
            setPadding(0, UiStyle.dp(this@ManageActivity, 14), 0, UiStyle.dp(this@ManageActivity, 4))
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
            minimumHeight = UiStyle.dp(this@ManageActivity, 48)
            background = UiStyle.roundedSurface(
                fillColor = UiStyle.color(this@ManageActivity, R.color.surface_elevated),
                radiusPx = UiStyle.dpF(this@ManageActivity, 6f),
                strokeColor = UiStyle.color(this@ManageActivity, R.color.divider_subtle),
                strokeWidthPx = maxOf(1, UiStyle.dp(this@ManageActivity, 1))
            )
            setPadding(
                UiStyle.dp(this@ManageActivity, 12),
                UiStyle.dp(this@ManageActivity, 10),
                UiStyle.dp(this@ManageActivity, 12),
                UiStyle.dp(this@ManageActivity, 10)
            )
            isClickable = true
            isFocusable = true

            addView(
                TextView(this@ManageActivity).apply {
                    text = currentAppName
                    typeface = font
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    setTextColor(
                        UiStyle.color(
                            this@ManageActivity,
                            if (draft.packageName.isNotEmpty()) R.color.text_primary else R.color.text_secondary
                        )
                    )
                    setSingleLine(true)
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )

            addView(
                TextView(this@ManageActivity).apply {
                    text = getString(R.string.action_change_short)
                    typeface = font
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                    setTextColor(UiStyle.color(this@ManageActivity, R.color.accent_soft))
                    setPadding(UiStyle.dp(this@ManageActivity, 8), 0, 0, 0)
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
                    val intent = Intent(this@ManageActivity, AppListActivity::class.java).apply {
                        putExtra(AppListActivity.EXTRA_MODE, AppListActivity.MODE_PICK)
                        putExtra(AppListActivity.EXTRA_TITLE, labelToKeep)
                        putExtra(AppListActivity.EXTRA_TARGET_ITEM_ID, draft.itemId)
                        putExtra(AppListActivity.EXTRA_CURRENT_PACKAGE, draft.packageName)
                        putExtra(AppListActivity.EXTRA_CURRENT_CLASS, draft.className)
                    }
                    startActivity(intent)
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                } else {
                    draft.label = entered
                    pendingDraft = draft
                    val intent = Intent(this@ManageActivity, AppListActivity::class.java).apply {
                        putExtra(AppListActivity.EXTRA_MODE, AppListActivity.MODE_PICK)
                        putExtra(AppListActivity.EXTRA_TITLE, getString(R.string.pick_app_title))
                    }
                    startActivityForResult(intent, REQ_PICK_APP)
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                }
            }
        }

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, UiStyle.dp(this@ManageActivity, 16), 0, 0)
        }

        buttonRow.addView(UiStyle.makeActionText(
            this,
            getString(R.string.action_cancel),
            colorRes = R.color.text_secondary,
            textSizeSp = 15.5f,
            leftPaddingDp = 16,
            rightPaddingDp = 16,
            verticalPaddingDp = 10
        ).apply {
            setOnClickListener { dialog.dismiss() }
        })

        buttonRow.addView(UiStyle.makeActionText(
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
                        this@ManageActivity,
                        getString(R.string.toast_enter_name),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setOnClickListener
                }
                if (draft.itemId == null) {
                    prefs.addItem(entered, draft.packageName, draft.className, appRepo)
                    Toast.makeText(
                        this@ManageActivity,
                        getString(R.string.toast_added, entered),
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
                renderContent()
            }
        })

        content.addView(title)
        content.addView(nameLabel)
        content.addView(
            nameInput,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = UiStyle.dp(this@ManageActivity, 4)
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
                    renderContent()
                }
            }
            content.addView(unlinkBtn)
        }
        content.addView(buttonRow)
        dialog.show()
    }

    private fun showDeleteConfirmDialog(item: LauncherItem) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                UiStyle.dp(this@ManageActivity, 20),
                UiStyle.dp(this@ManageActivity, 18),
                UiStyle.dp(this@ManageActivity, 20),
                UiStyle.dp(this@ManageActivity, 12)
            )
        }
        val dialog = UiStyle.createDarkDialog(this, content)
        content.addView(TextView(this).apply {
            text = getString(R.string.dialog_delete_confirm, item.label)
            typeface = UiStyle.font(this@ManageActivity)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setTextColor(UiStyle.color(this@ManageActivity, R.color.text_primary))
            setPadding(0, 0, 0, UiStyle.dp(this@ManageActivity, 12))
        })
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        row.addView(UiStyle.makeActionText(this, getString(R.string.action_cancel), colorRes = R.color.text_secondary, textSizeSp = 15.5f, leftPaddingDp = 16, rightPaddingDp = 16, verticalPaddingDp = 10).apply {
            setOnClickListener { dialog.dismiss() }
        })
        row.addView(UiStyle.makeActionText(this, getString(R.string.action_delete), colorRes = R.color.danger_soft, textSizeSp = 15.5f, leftPaddingDp = 16, rightPaddingDp = 16, verticalPaddingDp = 10).apply {
            setOnClickListener {
                prefs.deleteItem(item.id, appRepo)
                dialog.dismiss()
                renderContent()
                Toast.makeText(
                    this@ManageActivity,
                    getString(R.string.toast_deleted, item.label),
                    Toast.LENGTH_SHORT
                ).show()
            }
        })
        content.addView(row)
        dialog.show()
    }

    private fun showResetConfirmDialog() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                UiStyle.dp(this@ManageActivity, 20),
                UiStyle.dp(this@ManageActivity, 18),
                UiStyle.dp(this@ManageActivity, 20),
                UiStyle.dp(this@ManageActivity, 12)
            )
        }
        val dialog = UiStyle.createDarkDialog(this, content)
        content.addView(TextView(this).apply {
            text = getString(R.string.dialog_reset_confirm)
            typeface = UiStyle.font(this@ManageActivity)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setTextColor(UiStyle.color(this@ManageActivity, R.color.text_primary))
            setPadding(0, 0, 0, UiStyle.dp(this@ManageActivity, 12))
        })
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        row.addView(UiStyle.makeActionText(this, getString(R.string.action_cancel), colorRes = R.color.text_secondary, textSizeSp = 15.5f, leftPaddingDp = 16, rightPaddingDp = 16, verticalPaddingDp = 10).apply {
            setOnClickListener { dialog.dismiss() }
        })
        row.addView(UiStyle.makeActionText(this, getString(R.string.action_reset_defaults), colorRes = R.color.danger_soft, textSizeSp = 15.5f, leftPaddingDp = 16, rightPaddingDp = 16, verticalPaddingDp = 10).apply {
            setOnClickListener {
                prefs.resetToDefaults(appRepo)
                dialog.dismiss()
                renderContent()
                Toast.makeText(
                    this@ManageActivity,
                    getString(R.string.toast_reset),
                    Toast.LENGTH_SHORT
                ).show()
            }
        })
        content.addView(row)
        dialog.show()
    }

    private fun openHomeSettingsChooser() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            } else {
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(Intent.createChooser(homeIntent, getString(R.string.action_set_default_home)))
            }
        } catch (_: Exception) {
            Toast.makeText(this, getString(R.string.toast_home_hint), Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        private const val REQ_PICK_APP = 2001
    }
}
