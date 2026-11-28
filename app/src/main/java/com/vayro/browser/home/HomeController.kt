package com.vayro.browser.home

import android.content.DialogInterface
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.vayro.browser.R
import com.vayro.browser.VayroApplication
import com.vayro.browser.core.HostUtil
import com.vayro.browser.core.UrlResolver
import com.vayro.browser.data.Category
import com.vayro.browser.data.Entry
import com.vayro.browser.data.Shortcut
import com.vayro.browser.data.SiteGroup
import com.vayro.browser.data.Workspace
import com.vayro.browser.databinding.ActivityMainBinding
import com.vayro.browser.databinding.DialogEntryBinding
import com.vayro.browser.databinding.ItemGroupBinding

/** يبني أقسام الصفحة الرئيسية حسب إعدادات المستخدم وبيانات المساحة الحالية. */
class HomeController(
    private val activity: AppCompatActivity,
    private val app: VayroApplication,
    private val binding: ActivityMainBinding,
    private val onOpenUrl: (String) -> Unit,
    private val onShowWorkspaces: () -> Unit,
    private val onShowCustomize: () -> Unit
) {
    private val inflater = LayoutInflater.from(activity)

    init {
        binding.workspaceLabel.setOnClickListener { onShowWorkspaces() }
        binding.customizeButton.setOnClickListener { onShowCustomize() }
    }

    /** نتائج الاستعلامات الخمسة تصل بشكل غير متزامن؛ نرسم عند وصولها كلها. */
    private class Data {
        var workspaces: List<Workspace> = emptyList()
        var shortcuts: List<Shortcut> = emptyList()
        var categories: List<Category> = emptyList()
        var groups: List<SiteGroup> = emptyList()
        var bookmarks: List<Entry> = emptyList()
        var recent: List<Entry> = emptyList()
    }

    fun refresh() {
        val data = Data()
        var pending = 6
        fun arrived() {
            if (--pending == 0) render(data)
        }
        app.workspaces.all { data.workspaces = it; arrived() }
        app.shortcuts.all { data.shortcuts = it; arrived() }
        app.siteGroups.all { data.groups = it; arrived() }
        app.bookmarks.all { data.bookmarks = it; arrived() }
        app.history.recent(MAX_TILES) { data.recent = it; arrived() }
        app.categories.all { data.categories = it; arrived() }
    }

    // التصنيف المحدد في شريط التصنيفات (null = الكل) وآخر بيانات رُسمت (لإعادة الرسم دون استعلام)
    private var selectedCategoryId: Long? = null
    private var lastData: Data? = null

    private fun render(data: Data) {
        lastData = data
        if (data.categories.none { it.id == selectedCategoryId }) selectedCategoryId = null // التصنيف حُذف
        val settings = app.homeSettings.load()

        binding.homeContainer.setBackgroundResource(
            when (settings.background) {
                HomeBackground.DEFAULT -> 0
                HomeBackground.VIOLET -> R.drawable.bg_home_violet
                HomeBackground.CYAN -> R.drawable.bg_home_cyan
                HomeBackground.DEEP -> R.drawable.bg_home_deep
            }.let { if (it == 0) R.color.vayro_background else it }
        )

        val current = data.workspaces.firstOrNull { it.id == app.workspaces.currentId }
        binding.workspaceLabel.text = activity.getString(
            R.string.home_workspace_label, current?.let { "${it.emoji} ${it.name}" } ?: ""
        )

        val content = binding.homeContent
        content.removeAllViews()
        val sections = HomeLayout.visible(settings)
        if (sections.isEmpty()) {
            content.addView(hint(R.string.home_hint))
            return
        }
        sections.forEach { section ->
            when (section) {
                HomeSection.SHORTCUTS -> {
                    content.addView(header(R.string.section_shortcuts, R.string.action_add_short) { showEntryDialog(null, data.categories) })
                    content.addView(categoryChips(data))
                    val shown = data.shortcuts.filter { selectedCategoryId == null || it.categoryId == selectedCategoryId }
                    if (shown.isEmpty()) content.addView(hint(R.string.home_shortcuts_empty))
                    else content.addView(
                        grid(
                            shown.map { tile(it) }, settings.cardSize,
                            onClick = { t -> data.shortcuts.firstOrNull { it.id == t.id }?.let { openEntry(it) } },
                            onLong = { t -> data.shortcuts.firstOrNull { it.id == t.id }?.let { entryOptions(it, data.categories) } }
                        )
                    )
                }
                HomeSection.GROUPS -> {
                    content.addView(header(R.string.section_groups, R.string.action_new_short) { newGroupDialog() })
                    if (data.groups.isEmpty()) content.addView(hint(R.string.home_groups_empty))
                    else data.groups.forEach { content.addView(groupCard(it)) }
                }
                HomeSection.BOOKMARKS -> {
                    content.addView(header(R.string.section_bookmarks, null) {})
                    if (data.bookmarks.isEmpty()) content.addView(hint(R.string.library_bookmarks_empty))
                    else content.addView(grid(data.bookmarks.take(MAX_TILES).map { Tile(it.id, it.title.orEmpty(), it.url) }, settings.cardSize))
                }
                HomeSection.RECENT -> {
                    content.addView(header(R.string.section_recent, null) {})
                    if (data.recent.isEmpty()) content.addView(hint(R.string.library_history_empty))
                    else content.addView(grid(data.recent.map { Tile(it.id, it.title.orEmpty(), it.url) }, settings.cardSize))
                }
            }
        }
    }

    // ---- عناصر الواجهة ----

    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()

    private fun header(titleRes: Int, actionRes: Int?, onAction: () -> Unit): View {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, dp(20), 0, dp(4))
        }
        row.addView(TextView(activity).apply {
            setText(titleRes)
            setTextColor(activity.getColor(R.color.vayro_text))
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (actionRes != null) {
            row.addView(MaterialButton(activity, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
                setText(actionRes)
                setOnClickListener { onAction() }
            })
        }
        return row
    }

    private fun hint(textRes: Int) = TextView(activity).apply {
        setText(textRes)
        setTextColor(activity.getColor(R.color.vayro_text_secondary))
        textSize = 13f
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun grid(
        tiles: List<Tile>,
        size: CardSize,
        onClick: (Tile) -> Unit = { onOpenUrl(it.url) },
        onLong: ((Tile) -> Unit)? = null
    ): RecyclerView =
        RecyclerView(activity).apply {
            layoutManager = GridLayoutManager(activity, size.columns)
            isNestedScrollingEnabled = false // التمرير للصفحة كلها لا للشبكة
            adapter = TileAdapter(tiles, size, onClick, onLong)
        }

    private fun groupCard(group: SiteGroup): View {
        val b = ItemGroupBinding.inflate(inflater, binding.homeContent, false)
        b.groupName.text = group.name
        b.groupCount.text = activity.getString(R.string.group_sites_count, group.items.size)
        b.groupOpen.setOnClickListener { openGroup(group) }
        b.groupMore.setOnClickListener { anchor ->
            PopupMenu(activity, anchor).apply {
                menuInflater.inflate(R.menu.group_menu, menu)
                setOnMenuItemClickListener { item ->
                    when (item.itemId) {
                        R.id.group_open_all -> openGroup(group)
                        R.id.group_share -> shareGroup(group)
                        R.id.group_rename -> renameGroupDialog(group)
                        R.id.group_edit_sites -> editSitesDialog(group)
                        R.id.group_delete -> confirmDeleteGroup(group)
                    }
                    true
                }
                show()
            }
        }
        return b.root
    }

    // ---- أفعال ----

    /** فتح المجموعة كلها بضغطة واحدة (مع تأكيد إذا كثرت المواقع). */
    private fun openGroup(group: SiteGroup) {
        val urls = GroupPlan.urlsToOpen(group.items.map { it.url })
        if (urls.isEmpty()) {
            Toast.makeText(activity, R.string.group_empty, Toast.LENGTH_SHORT).show()
            return
        }
        if (urls.size > GroupPlan.CONFIRM_ABOVE) {
            MaterialAlertDialogBuilder(activity)
                .setMessage(activity.getString(R.string.group_open_many, urls.size))
                .setPositiveButton(R.string.group_open_all) { _, _ -> app.tabManager.openAllInNewTabs(urls) }
                .setNegativeButton(R.string.action_cancel, null)
                .show()
        } else {
            app.tabManager.openAllInNewTabs(urls)
        }
    }

    // ================= المواقع والتطبيقات والتصنيفات الشخصية (البند 22) =================

    private fun tile(s: Shortcut): Tile {
        val platform = if (s.kind == Shortcut.KIND_APP) {
            activity.getString(if (s.platform == Shortcut.PLATFORM_WINDOWS) R.string.platform_windows else R.string.platform_android)
        } else null
        return Tile(s.id, s.title, s.url, s.icon, platform)
    }

    /** شريط التصنيفات: «الكل» ثم تصنيفاتك، ثم زر ⋯ لإدارتها. اختيار تصنيف يصفّي الشبكة. */
    private fun categoryChips(data: Data): View {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(4))
        }
        fun chip(label: String, selected: Boolean, onClick: () -> Unit): Chip = Chip(activity).apply {
            text = label
            isCheckable = true
            isChecked = selected
            setOnClickListener { onClick() }
        }
        row.addView(chip(activity.getString(R.string.cat_all), selectedCategoryId == null) {
            selectedCategoryId = null
            lastData?.let { render(it) }
        })
        data.categories.forEach { c ->
            row.addView(chip(c.name, selectedCategoryId == c.id) {
                selectedCategoryId = c.id
                lastData?.let { render(it) }
            })
        }
        val manage = chip("⋯", false) { showCategoriesDialog(data.categories) }
        manage.isCheckable = false
        row.addView(manage)
        return HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }
    }

    /** تطبيق من متجر Google Play يُفتح في تطبيق المتجر، وغير ذلك يُفتح رابطه في المتصفح. */
    private fun openEntry(s: Shortcut) {
        if (s.kind == Shortcut.KIND_APP) {
            val external = AppLinks.externalUri(s.url)
            if (external != null) {
                try {
                    activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(external)))
                    return
                } catch (e: Exception) {
                    // لا يوجد تطبيق متجر: نفتح الرابط في المتصفح
                }
            }
        }
        onOpenUrl(s.url)
    }

    private fun entryOptions(s: Shortcut, categories: List<Category>) {
        val labels = listOf(R.string.entry_edit, R.string.entry_move, R.string.group_share, R.string.dl_action_delete)
            .map { activity.getString(it) }.toTypedArray()
        MaterialAlertDialogBuilder(activity)
            .setTitle(s.title)
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> showEntryDialog(s, categories)
                    1 -> moveToCategoryDialog(s, categories)
                    2 -> shareEntry(s)
                    3 -> confirmDeleteEntry(s)
                }
            }
            .show()
    }

    private fun moveToCategoryDialog(s: Shortcut, categories: List<Category>) {
        val names = (listOf(activity.getString(R.string.entry_no_category)) + categories.map { it.name }).toTypedArray()
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.entry_move)
            .setItems(names) { _, which ->
                app.shortcuts.setCategory(s.id, if (which == 0) null else categories[which - 1].id)
                app.notifyHomeChanged()
            }
            .show()
    }

    private fun confirmDeleteEntry(s: Shortcut) {
        MaterialAlertDialogBuilder(activity)
            .setMessage(activity.getString(R.string.confirm_delete_named, s.title))
            .setPositiveButton(R.string.dl_action_delete) { _, _ ->
                app.shortcuts.delete(s.id)
                app.notifyHomeChanged()
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun shareText(subject: String, text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        activity.startActivity(Intent.createChooser(send, activity.getString(R.string.group_share)))
    }

    private fun shareEntry(s: Shortcut) {
        shareText(s.title, listOf(s.title, s.url, s.description).filter { it.isNotBlank() }.joinToString("\n"))
    }

    /** مشاركة قائمة تصنيف كنص: اسمه ثم «العنوان: الرابط» لكل عنصر. */
    private fun shareCategory(c: Category, shortcuts: List<Shortcut>) {
        val items = shortcuts.filter { it.categoryId == c.id && UrlResolver.isWebUrl(it.url) }
        if (items.isEmpty()) {
            Toast.makeText(activity, R.string.group_empty, Toast.LENGTH_SHORT).show()
            return
        }
        shareText(c.name, c.name + "\n" + items.joinToString("\n") { it.title + ": " + it.url })
    }

    // ---- إضافة/تعديل موقع أو تطبيق ----

    private fun showEntryDialog(existing: Shortcut?, categories: List<Category>) {
        val b = DialogEntryBinding.inflate(inflater)
        b.kindGroup.check(if (existing?.kind == Shortcut.KIND_APP) R.id.kindApp else R.id.kindSite)
        b.platformGroup.check(if (existing?.platform == Shortcut.PLATFORM_WINDOWS) R.id.platWindows else R.id.platAndroid)
        // منصة التطبيق تظهر عند اختيار «تطبيق» فقط
        fun syncKind() {
            b.platformGroup.visibility = if (b.kindGroup.checkedButtonId == R.id.kindApp) View.VISIBLE else View.GONE
        }
        syncKind()
        b.kindGroup.addOnButtonCheckedListener { _, _, _ -> syncKind() }

        b.etTitle.setText(existing?.title.orEmpty())
        b.etUrl.setText(existing?.url.orEmpty())
        b.etDescription.setText(existing?.description.orEmpty())
        b.etIcon.setText(existing?.icon.orEmpty())

        val names = listOf(activity.getString(R.string.entry_no_category)) + categories.map { it.name }
        b.categorySpinner.adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, names)
        val preset = existing?.categoryId ?: selectedCategoryId // تصنيف جديد يبدأ بالتصنيف المحدد حالياً
        b.categorySpinner.setSelection(if (preset == null) 0 else categories.indexOfFirst { it.id == preset } + 1)

        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(if (existing == null) R.string.dialog_add_entry else R.string.entry_edit)
            .setView(b.root)
            .setPositiveButton(R.string.action_save, null)
            .setNegativeButton(R.string.action_cancel, null)
            .create()
        // الحفظ لا يُغلق الحوار إن كان المدخل غير صالح
        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                if (saveEntry(existing, b, categories)) dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun saveEntry(existing: Shortcut?, b: DialogEntryBinding, categories: List<Category>): Boolean {
        val site = UrlResolver.asSiteUrl(b.etUrl.text.toString())
        if (site == null) {
            Toast.makeText(activity, R.string.invalid_url, Toast.LENGTH_SHORT).show()
            return false
        }
        val isApp = b.kindGroup.checkedButtonId == R.id.kindApp
        val platform = when {
            !isApp -> ""
            b.platformGroup.checkedButtonId == R.id.platWindows -> Shortcut.PLATFORM_WINDOWS
            else -> Shortcut.PLATFORM_ANDROID
        }
        val position = b.categorySpinner.selectedItemPosition
        val entry = Shortcut(
            id = existing?.id ?: 0L,
            title = b.etTitle.text.toString().trim().ifBlank { HostUtil.hostOf(site).orEmpty() },
            url = site,
            kind = if (isApp) Shortcut.KIND_APP else Shortcut.KIND_SITE,
            categoryId = if (position <= 0) null else categories.getOrNull(position - 1)?.id,
            description = b.etDescription.text.toString().trim(),
            platform = platform,
            icon = b.etIcon.text.toString().trim()
        )
        if (existing == null) {
            app.shortcuts.add(entry) { app.notifyHomeChanged() }
        } else {
            app.shortcuts.update(entry)
            app.notifyHomeChanged()
        }
        return true
    }

    // ---- إدارة التصنيفات ----

    private fun showCategoriesDialog(categories: List<Category>) {
        val builder = MaterialAlertDialogBuilder(activity).setTitle(R.string.categories_title)
        if (categories.isEmpty()) {
            builder.setMessage(R.string.categories_empty)
        } else {
            builder.setItems(categories.map { it.name }.toTypedArray()) { _, which ->
                categoryActions(categories[which], categories)
            }
        }
        builder
            .setPositiveButton(R.string.category_new) { _, _ -> categoryNameDialog(null) }
            .setNegativeButton(R.string.action_close, null)
            .show()
    }

    private fun categoryActions(c: Category, all: List<Category>) {
        val labels = listOf(R.string.group_rename, R.string.section_move_up, R.string.section_move_down, R.string.group_share, R.string.dl_action_delete)
            .map { activity.getString(it) }.toTypedArray()
        MaterialAlertDialogBuilder(activity)
            .setTitle(c.name)
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> categoryNameDialog(c)
                    1, 2 -> {
                        val ids = Ordering.move(all.map { it.id }, c.id, if (which == 1) -1 else 1)
                        app.categories.saveOrder(ids)
                        app.notifyHomeChanged()
                    }
                    3 -> lastData?.let { shareCategory(c, it.shortcuts) }
                    4 -> confirmDeleteCategory(c)
                }
            }
            .show()
    }

    /** اسم تصنيف: جديد (existing=null) أو إعادة تسمية. */
    private fun categoryNameDialog(existing: Category?) {
        val name = input(R.string.field_category_name, existing?.name.orEmpty())
        MaterialAlertDialogBuilder(activity)
            .setTitle(if (existing == null) R.string.category_new else R.string.group_rename)
            .setView(dialogContent(name))
            .setPositiveButton(R.string.action_save) { _, _ ->
                val value = name.text.toString().trim()
                if (value.isNotEmpty()) {
                    if (existing == null) app.categories.create(value) { app.notifyHomeChanged() }
                    else {
                        app.categories.rename(existing.id, value)
                        app.notifyHomeChanged()
                    }
                }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun confirmDeleteCategory(c: Category) {
        MaterialAlertDialogBuilder(activity)
            .setMessage(activity.getString(R.string.confirm_delete_named, c.name))
            .setPositiveButton(R.string.dl_action_delete) { _, _ ->
                app.categories.delete(c.id) // العناصر تبقى بلا تصنيف
                app.notifyHomeChanged()
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    /** مشاركة المجموعة كنص: اسمها ثم رابط في كل سطر (روابط الويب فقط). */
    private fun shareGroup(group: SiteGroup) {
        val urls = GroupPlan.urlsToOpen(group.items.map { it.url })
        if (urls.isEmpty()) {
            Toast.makeText(activity, R.string.group_empty, Toast.LENGTH_SHORT).show()
            return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, group.name)
            putExtra(Intent.EXTRA_TEXT, group.name + "\n" + urls.joinToString("\n"))
        }
        activity.startActivity(Intent.createChooser(send, activity.getString(R.string.group_share)))
    }

    private fun input(hintRes: Int, initial: String = ""): EditText = EditText(activity).apply {
        setHint(hintRes)
        setText(initial)
        setSingleLine()
    }

    private fun dialogContent(vararg fields: EditText): LinearLayout =
        LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
            fields.forEach { addView(it) }
        }

    private fun addShortcutDialog() {
        val title = input(R.string.field_title)
        val url = input(R.string.field_url)
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.dialog_add_shortcut)
            .setView(dialogContent(title, url))
            .setPositiveButton(R.string.action_save) { _, _ ->
                val site = UrlResolver.asSiteUrl(url.text.toString())
                if (site == null) {
                    Toast.makeText(activity, R.string.invalid_url, Toast.LENGTH_SHORT).show()
                } else {
                    val name = title.text.toString().trim().ifBlank { HostUtil.hostOf(site).orEmpty() }
                    app.shortcuts.add(name, site) { app.notifyHomeChanged() }
                }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun confirmDeleteShortcut(tile: Tile) {
        MaterialAlertDialogBuilder(activity)
            .setMessage(activity.getString(R.string.confirm_delete_named, tile.title))
            .setPositiveButton(R.string.dl_action_delete) { _, _ ->
                app.shortcuts.delete(tile.id)
                app.notifyHomeChanged()
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun newGroupDialog() {
        val name = input(R.string.field_group_name)
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.dialog_new_group)
            .setView(dialogContent(name))
            .setPositiveButton(R.string.action_save) { _, _ ->
                val value = name.text.toString().trim()
                if (value.isNotEmpty()) app.siteGroups.create(value) { app.notifyHomeChanged() }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun renameGroupDialog(group: SiteGroup) {
        val name = input(R.string.field_group_name, group.name)
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.group_rename)
            .setView(dialogContent(name))
            .setPositiveButton(R.string.action_save) { _, _ ->
                val value = name.text.toString().trim()
                if (value.isNotEmpty()) {
                    app.siteGroups.rename(group.id, value)
                    app.notifyHomeChanged()
                }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    /** قائمة مواقع المجموعة بخيارات؛ ما يُزال تحديده يُحذف عند الحفظ. */
    private fun editSitesDialog(group: SiteGroup) {
        if (group.items.isEmpty()) {
            Toast.makeText(activity, R.string.group_empty, Toast.LENGTH_SHORT).show()
            return
        }
        val labels = group.items.map { it.title?.takeIf { t -> t.isNotBlank() } ?: it.url }.toTypedArray()
        val keep = BooleanArray(labels.size) { true }
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.group_edit_sites)
            .setMultiChoiceItems(labels, keep) { _, which, checked -> keep[which] = checked }
            .setPositiveButton(R.string.action_save) { _, _ ->
                group.items.forEachIndexed { i, item -> if (!keep[i]) app.siteGroups.removeItem(item.id) }
                app.notifyHomeChanged()
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun confirmDeleteGroup(group: SiteGroup) {
        MaterialAlertDialogBuilder(activity)
            .setMessage(activity.getString(R.string.confirm_delete_named, group.name))
            .setPositiveButton(R.string.dl_action_delete) { _, _ ->
                app.siteGroups.delete(group.id)
                app.notifyHomeChanged()
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private companion object {
        const val MAX_TILES = 8
    }
}
