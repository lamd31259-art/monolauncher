package com.example

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.example.data.AppRepository
import com.example.data.LauncherPrefs
import com.example.model.InstalledApp
import com.example.ui.UiStyle
import java.util.Locale

class AppListActivity : Activity() {

    private lateinit var prefs: LauncherPrefs
    private lateinit var appRepo: AppRepository

    private var mode: String = MODE_BROWSE
    private var targetItemId: String? = null
    private var createNewOnPick: Boolean = false
    private var newItemLabel: String = ""
    private var currentPackageName: String = ""
    private var currentClassName: String = ""
    private var allApps: List<InstalledApp> = emptyList()
    private var filteredApps: List<InstalledApp> = emptyList()

    private lateinit var adapter: AppListAdapter
    private lateinit var rootContainer: LinearLayout
    private lateinit var progressBar: ProgressBar
    private lateinit var emptyView: TextView
    private lateinit var listView: ListView
    private lateinit var clearButton: TextView
    private lateinit var searchInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = LauncherPrefs(this)
        appRepo = AppRepository(this)
        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_BROWSE
        targetItemId = intent.getStringExtra(EXTRA_TARGET_ITEM_ID)
        createNewOnPick = intent.getBooleanExtra(EXTRA_CREATE_NEW, false)
        newItemLabel = intent.getStringExtra(EXTRA_NEW_LABEL).orEmpty().trim()
        currentPackageName = intent.getStringExtra(EXTRA_CURRENT_PACKAGE).orEmpty()
        currentClassName = intent.getStringExtra(EXTRA_CURRENT_CLASS).orEmpty()

        buildUi()
        loadAppsAsync()
    }

    override fun onResume() {
        super.onResume()
        val settings = prefs.loadSettings()
        UiStyle.applySystemBars(this, fullscreen = false)
        UiStyle.applySafePadding(rootContainer, includeStatusBarWhenHidden = true)
        if (!settings.fullscreenMode) {
            UiStyle.applySystemBars(this, fullscreen = false)
        }
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    private fun buildUi() {
        val font = UiStyle.font(this)

        rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(UiStyle.color(this@AppListActivity, R.color.bg_base))
        }

        // Top bar
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                UiStyle.dp(this@AppListActivity, 4),
                UiStyle.dp(this@AppListActivity, 8),
                UiStyle.dp(this@AppListActivity, 16),
                UiStyle.dp(this@AppListActivity, 4)
            )
        }

        val backBtn = TextView(this).apply {
            text = "‹"
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
            setTextColor(UiStyle.color(this@AppListActivity, R.color.text_primary))
            gravity = Gravity.CENTER
            minWidth = UiStyle.dp(this@AppListActivity, 48)
            minHeight = UiStyle.dp(this@AppListActivity, 48)
            contentDescription = getString(R.string.cd_back)
            background = UiStyle.subtlePressSelector(this@AppListActivity, cornerRadiusDp = 6)
            isClickable = true
            isFocusable = true
            setOnClickListener { finish() }
        }

        val customTitle = intent.getStringExtra(EXTRA_TITLE)
        val titleText = when {
            !customTitle.isNullOrBlank() -> customTitle
            mode == MODE_PICK -> getString(R.string.pick_app_title)
            else -> getString(R.string.all_apps_title)
        }

        val titleView = TextView(this).apply {
            text = titleText
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTextColor(UiStyle.color(this@AppListActivity, R.color.text_primary))
            ellipsize = TextUtils.TruncateAt.END
            setSingleLine(true)
            setPadding(UiStyle.dp(this@AppListActivity, 4), 0, 0, 0)
        }

        header.addView(backBtn)
        header.addView(
            titleView,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        rootContainer.addView(header)

        // Search row
        val searchBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = UiStyle.roundedSurface(
                fillColor = UiStyle.color(this@AppListActivity, R.color.surface_panel),
                radiusPx = UiStyle.dpF(this@AppListActivity, 8f),
                strokeColor = UiStyle.color(this@AppListActivity, R.color.divider_subtle),
                strokeWidthPx = maxOf(1, UiStyle.dp(this@AppListActivity, 1))
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                val mh = UiStyle.dp(this@AppListActivity, 16)
                setMargins(mh, UiStyle.dp(this@AppListActivity, 6), mh, UiStyle.dp(this@AppListActivity, 10))
            }
        }

        searchInput = EditText(this).apply {
            hint = getString(R.string.hint_search_apps)
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            setTextColor(UiStyle.color(this@AppListActivity, R.color.text_primary))
            setHintTextColor(UiStyle.color(this@AppListActivity, R.color.text_muted))
            background = null
            setSingleLine(true)
            minHeight = UiStyle.dp(this@AppListActivity, 48)
            setPadding(
                UiStyle.dp(this@AppListActivity, 14),
                UiStyle.dp(this@AppListActivity, 10),
                UiStyle.dp(this@AppListActivity, 6),
                UiStyle.dp(this@AppListActivity, 10)
            )
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    val query = s?.toString().orEmpty()
                    clearButton.visibility = if (query.isEmpty()) View.GONE else View.VISIBLE
                    applyFilter(query)
                }
                override fun afterTextChanged(s: Editable?) = Unit
            })
        }

        clearButton = TextView(this).apply {
            text = "×"
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTextColor(UiStyle.color(this@AppListActivity, R.color.text_secondary))
            gravity = Gravity.CENTER
            minWidth = UiStyle.dp(this@AppListActivity, 48)
            minHeight = UiStyle.dp(this@AppListActivity, 48)
            contentDescription = getString(R.string.cd_clear_search)
            background = UiStyle.subtlePressSelector(this@AppListActivity, cornerRadiusDp = 6)
            visibility = View.GONE
            isClickable = true
            isFocusable = true
            setOnClickListener { searchInput.setText("") }
        }

        searchBox.addView(
            searchInput,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        searchBox.addView(clearButton)
        rootContainer.addView(searchBox)

        // Content area
        val contentFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        adapter = AppListAdapter()
        listView = ListView(this).apply {
            this.adapter = this@AppListActivity.adapter
            divider = null
            dividerHeight = 0
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setOnItemClickListener { _, _, position, _ ->
                val app = filteredApps.getOrNull(position) ?: return@setOnItemClickListener
                handleAppClick(app)
            }
            setOnItemLongClickListener { _, _, position, _ ->
                if (mode == MODE_BROWSE) {
                    val app = filteredApps.getOrNull(position) ?: return@setOnItemLongClickListener false
                    showPinDialog(app)
                    true
                } else {
                    false
                }
            }
        }

        progressBar = ProgressBar(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        emptyView = TextView(this).apply {
            text = getString(R.string.empty_apps_search)
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            setTextColor(UiStyle.color(this@AppListActivity, R.color.text_muted))
            gravity = Gravity.CENTER
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        contentFrame.addView(listView)
        contentFrame.addView(progressBar)
        contentFrame.addView(emptyView)
        rootContainer.addView(contentFrame)

        setContentView(rootContainer)
    }

    private fun loadAppsAsync() {
        progressBar.visibility = View.VISIBLE
        Thread {
            val loaded = appRepo.getInstalledApps(includeIcons = true)
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                allApps = loaded
                progressBar.visibility = View.GONE
                applyFilter(searchInput.text?.toString().orEmpty())
            }
        }.start()
    }

    private fun applyFilter(rawQuery: String) {
        val query = rawQuery.trim().lowercase(Locale.getDefault())
        filteredApps = if (query.isEmpty()) {
            allApps
        } else {
            allApps.filter {
                it.label.lowercase(Locale.getDefault()).contains(query) ||
                    it.packageName.lowercase(Locale.getDefault()).contains(query)
            }
        }
        adapter.notifyDataSetChanged()
        emptyView.visibility = if (progressBar.visibility == View.GONE && filteredApps.isEmpty()) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    private fun handleAppClick(app: InstalledApp) {
        if (mode == MODE_PICK) {
            val existingId = targetItemId
            when {
                !existingId.isNullOrEmpty() -> {
                    val updated = prefs.linkItem(existingId, app.packageName, app.className, appRepo)
                    if (updated != null) {
                        val settings = prefs.loadSettings()
                        val displayName = if (settings.forceLowercase) {
                            updated.label.lowercase(Locale.getDefault())
                        } else {
                            updated.label
                        }
                        Toast.makeText(
                            this,
                            getString(R.string.toast_linked, displayName, app.label),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    setResult(RESULT_OK)
                    finish()
                }
                createNewOnPick -> {
                    val settings = prefs.loadSettings()
                    val finalLabel = if (newItemLabel.isNotEmpty()) {
                        newItemLabel
                    } else if (settings.forceLowercase) {
                        app.label.lowercase(Locale.getDefault())
                    } else {
                        app.label
                    }
                    prefs.addItem(finalLabel, app.packageName, app.className, appRepo)
                    val shown = if (settings.forceLowercase) {
                        finalLabel.lowercase(Locale.getDefault())
                    } else {
                        finalLabel
                    }
                    Toast.makeText(
                        this,
                        getString(R.string.toast_added, shown),
                        Toast.LENGTH_SHORT
                    ).show()
                    setResult(RESULT_OK)
                    finish()
                }
                else -> {
                    val data = Intent().apply {
                        putExtra(EXTRA_RESULT_PACKAGE, app.packageName)
                        putExtra(EXTRA_RESULT_CLASS, app.className)
                        putExtra(EXTRA_RESULT_LABEL, app.label)
                    }
                    setResult(RESULT_OK, data)
                    finish()
                }
            }
        } else {
            val launched = appRepo.launchApp(app.packageName, app.className)
            if (!launched) {
                Toast.makeText(
                    this,
                    getString(R.string.toast_launch_failed, app.label),
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
            }
        }
    }

    private fun showPinDialog(app: InstalledApp) {
        val font = UiStyle.font(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                UiStyle.dp(this@AppListActivity, 20),
                UiStyle.dp(this@AppListActivity, 18),
                UiStyle.dp(this@AppListActivity, 20),
                UiStyle.dp(this@AppListActivity, 12)
            )
        }

        val title = TextView(this).apply {
            text = getString(R.string.action_add_to_home)
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            setTextColor(UiStyle.color(this@AppListActivity, R.color.text_primary))
            setPadding(0, 0, 0, UiStyle.dp(this@AppListActivity, 12))
        }

        val nameInput = EditText(this).apply {
            setText(app.label.lowercase(Locale.getDefault()))
            hint = getString(R.string.hint_shortcut_name)
            typeface = font
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            setTextColor(UiStyle.color(this@AppListActivity, R.color.text_primary))
            setHintTextColor(UiStyle.color(this@AppListActivity, R.color.text_muted))
            setSingleLine(true)
            minHeight = UiStyle.dp(this@AppListActivity, 48)
            background = UiStyle.roundedSurface(
                fillColor = UiStyle.color(this@AppListActivity, R.color.surface_elevated),
                radiusPx = UiStyle.dpF(this@AppListActivity, 6f),
                strokeColor = UiStyle.color(this@AppListActivity, R.color.divider_subtle),
                strokeWidthPx = maxOf(1, UiStyle.dp(this@AppListActivity, 1))
            )
            setPadding(
                UiStyle.dp(this@AppListActivity, 12),
                UiStyle.dp(this@AppListActivity, 10),
                UiStyle.dp(this@AppListActivity, 12),
                UiStyle.dp(this@AppListActivity, 10)
            )
        }

        val dialog = UiStyle.createDarkDialog(this, content)
        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(0, UiStyle.dp(this@AppListActivity, 14), 0, 0)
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
                        this@AppListActivity,
                        getString(R.string.toast_enter_name),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setOnClickListener
                }
                prefs.addItem(entered, app.packageName, app.className, appRepo)
                dialog.dismiss()
                Toast.makeText(
                    this@AppListActivity,
                    getString(R.string.toast_added, entered),
                    Toast.LENGTH_SHORT
                ).show()
            }
        })

        content.addView(title)
        content.addView(
            nameInput,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        content.addView(buttonRow)
        dialog.show()
    }

    private inner class AppListAdapter : BaseAdapter() {
        override fun getCount(): Int = filteredApps.size
        override fun getItem(position: Int): InstalledApp = filteredApps[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val holder: ViewHolder
            val row: LinearLayout

            if (convertView == null) {
                row = LinearLayout(this@AppListActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = UiStyle.dp(this@AppListActivity, 58)
                    setPadding(
                        UiStyle.dp(this@AppListActivity, 18),
                        UiStyle.dp(this@AppListActivity, 8),
                        UiStyle.dp(this@AppListActivity, 18),
                        UiStyle.dp(this@AppListActivity, 8)
                    )
                    background = UiStyle.subtlePressSelector(this@AppListActivity, cornerRadiusDp = 0)
                }

                val iconView = ImageView(this@AppListActivity).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    layoutParams = LinearLayout.LayoutParams(
                        UiStyle.dp(this@AppListActivity, 34),
                        UiStyle.dp(this@AppListActivity, 34)
                    ).apply {
                        rightMargin = UiStyle.dp(this@AppListActivity, 14)
                    }
                }

                val textCol = LinearLayout(this@AppListActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }

                val nameView = TextView(this@AppListActivity).apply {
                    typeface = UiStyle.font(this@AppListActivity)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
                    setTextColor(UiStyle.color(this@AppListActivity, R.color.text_primary))
                    setSingleLine(true)
                    ellipsize = TextUtils.TruncateAt.END
                }

                val pkgView = TextView(this@AppListActivity).apply {
                    typeface = UiStyle.font(this@AppListActivity)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    setTextColor(UiStyle.color(this@AppListActivity, R.color.text_muted))
                    setSingleLine(true)
                    ellipsize = TextUtils.TruncateAt.END
                }

                val currentTag = TextView(this@AppListActivity).apply {
                    text = getString(R.string.label_current_app)
                    typeface = UiStyle.font(this@AppListActivity)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTextColor(UiStyle.color(this@AppListActivity, R.color.accent_soft))
                    setPadding(UiStyle.dp(this@AppListActivity, 10), 0, 0, 0)
                    visibility = View.GONE
                }

                textCol.addView(nameView)
                textCol.addView(pkgView)
                row.addView(iconView)
                row.addView(textCol)
                row.addView(currentTag)

                holder = ViewHolder(iconView, nameView, pkgView, currentTag)
                row.tag = holder
            } else {
                row = convertView as LinearLayout
                holder = row.tag as ViewHolder
            }

            val app = getItem(position)
            holder.icon.setImageDrawable(app.icon)
            holder.icon.contentDescription = app.label
            holder.name.text = app.label
            holder.pkg.text = app.packageName
            val isCurrent = mode == MODE_PICK &&
                currentPackageName.isNotEmpty() &&
                app.packageName == currentPackageName &&
                (currentClassName.isEmpty() || app.className == currentClassName)
            holder.currentTag.visibility = if (isCurrent) View.VISIBLE else View.GONE
            return row
        }
    }

    private class ViewHolder(
        val icon: ImageView,
        val name: TextView,
        val pkg: TextView,
        val currentTag: TextView
    )

    companion object {
        const val EXTRA_MODE = "mode"
        const val EXTRA_TITLE = "title"
        const val EXTRA_TARGET_ITEM_ID = "target_item_id"
        const val EXTRA_CREATE_NEW = "create_new"
        const val EXTRA_NEW_LABEL = "new_label"
        const val EXTRA_CURRENT_PACKAGE = "current_package"
        const val EXTRA_CURRENT_CLASS = "current_class"
        const val MODE_BROWSE = "browse"
        const val MODE_PICK = "pick"

        const val EXTRA_RESULT_PACKAGE = "result_package"
        const val EXTRA_RESULT_CLASS = "result_class"
        const val EXTRA_RESULT_LABEL = "result_label"
    }
}
