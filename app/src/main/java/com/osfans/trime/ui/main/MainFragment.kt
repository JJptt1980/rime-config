/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ui.main

import android.os.Bundle
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import com.osfans.trime.BuildConfig
import com.osfans.trime.R
import com.osfans.trime.ime.keyboard.VoiceModel
import com.osfans.trime.ui.common.PaddingPreferenceFragment
import com.osfans.trime.util.addCategory
import com.osfans.trime.util.addPreference
import com.osfans.trime.util.navigateWithAnim
import com.osfans.trime.util.setup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainFragment : PaddingPreferenceFragment() {
    private val viewModel: MainViewModel by activityViewModels()

    override fun onStart() {
        super.onStart()
        viewModel.enableTopOptionsMenu()
    }

    override fun onStop() {
        viewModel.disableTopOptionsMenu()
        super.onStop()
    }

    // 12-20 中英文混講的語音：一格就能下載、看進度、取消、刪除
    private fun PreferenceGroup.addVoicePreference() {
        val pref = Preference(context)
        pref.setup("中英文語音", "", R.drawable.ic_baseline_keyboard_24) { onVoiceClick() }
        addPreference(pref)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                var before: VoiceModel.State? = null
                while (true) {
                    val now = withContext(Dispatchers.IO) { VoiceModel.state(requireContext().applicationContext) }
                    pref.summary = when (now) {
                        VoiceModel.State.None -> "中文夾英文也聽得懂，在手機上辨識、不用連網。點這裡下載（1.6 GB，用 Wi-Fi）"
                        VoiceModel.State.Ready -> "可以用了：點麥克風開始講，再點一下結束。點這裡可以刪除"
                        VoiceModel.State.Checking -> "下載完成，正在檢查檔案…"
                        is VoiceModel.State.Loading -> if (now.waiting) "等待 Wi-Fi（已下載 ${now.percent}%），點這裡取消" else "下載中 ${now.percent}%，可以先離開。點這裡取消"
                        is VoiceModel.State.Failed -> now.why
                    }
                    if (now == VoiceModel.State.Ready && before != null && before != now) (activity as? MainActivity)?.askVoicePermissions()
                    before = now
                    delay(1000)
                }
            }
        }
    }

    private fun onVoiceClick() {
        val ctx = requireContext()
        fun ask(title: String, msg: String, ok: String, run: () -> Unit) {
            AlertDialog.Builder(ctx).setTitle(title).setMessage(msg)
                .setPositiveButton(ok) { _, _ -> run() }.setNegativeButton("先不要", null).show()
        }
        when (VoiceModel.state(ctx)) {
            VoiceModel.State.Ready -> ask("刪除中英文語音？", "會空出 1.6 GB。之後麥克風改用手機內建的語音輸入，想用再下載。", "刪除") { VoiceModel.remove(ctx) }
            is VoiceModel.State.Loading -> ask("取消下載？", "已經下載的部分會刪掉。", "取消下載") { VoiceModel.remove(ctx) }
            VoiceModel.State.Checking -> {}
            else -> {
                val warn = if (VoiceModel.lowMemory(ctx)) "\n\n這支手機的記憶體比較小，可能會很慢或用不了，不建議下載。" else ""
                ask("下載中英文語音？", "使用聯發科的 Breeze ASR 25（免費）。聲音只在這支手機上辨識。\n\n要 1.6 GB，會等有 Wi-Fi 才下載。一句話大約要等幾秒，手機越新越快。$warn", "下載") {
                    VoiceModel.start(ctx)?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
                }
            }
        }
    }

    private fun PreferenceGroup.addDestinationPreference(
        @StringRes title: Int,
        @DrawableRes icon: Int,
        route: NavigationRoute,
    ) {
        addPreference(title, icon = icon) {
            findNavController().navigateWithAnim(route)
        }
    }

    override fun onCreatePreferences(
        savedInstanceState: Bundle?,
        rootKey: String?,
    ) {
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext()).apply {
            addDestinationPreference(
                R.string.schemata,
                R.drawable.ic_round_view_list_24,
                NavigationRoute.SchemaList,
            )
            addDestinationPreference(
                R.string.user_dictionary,
                R.drawable.ic_baseline_book_24,
                NavigationRoute.UserDict,
            )
            addDestinationPreference(
                R.string.profile,
                R.drawable.ic_baseline_snippet_folder_24,
                NavigationRoute.Profile,
            )
            // 12-14 使用者：手機上直接編輯快速片語、收藏夾
            if (!BuildConfig.ZHUYIN) { // 快速片語是給小鶴代碼用的，注音版沒接
                addPreference("快速片語", "代碼對應文字，跟 Mac 同步", R.drawable.ic_baseline_book_24) {
                    startActivity(android.content.Intent(requireContext(), PhraseEditActivity::class.java).putExtra(PhraseEditActivity.EXTRA_KIND, PhraseEditActivity.KIND_PHRASE))
                }
            }
            addPreference("收藏夾", if (BuildConfig.ZHUYIN) "常用的句子，只存在這支手機" else "常用的句子，跟 Mac 同步", R.drawable.ic_clipboard_24) {
                startActivity(android.content.Intent(requireContext(), PhraseEditActivity::class.java).putExtra(PhraseEditActivity.EXTRA_KIND, PhraseEditActivity.KIND_COLLECTION))
            }
            if (BuildConfig.ZHUYIN) addVoicePreference()
            addPreference("使用說明", "加片語、刪掉記住的詞、鍵盤用法", R.drawable.ic_baseline_book_24) {
                startActivity(android.content.Intent(requireContext(), HelpActivity::class.java))
            }
            addCategory("") {
                isIconSpaceReserved = false
                addDestinationPreference(
                    R.string.general,
                    R.drawable.ic_baseline_tune_24,
                    NavigationRoute.General,
                )
                addDestinationPreference(
                    R.string.virtual_keyboard,
                    R.drawable.ic_baseline_keyboard_24,
                    NavigationRoute.VirtualKeyboard,
                )
                addDestinationPreference(
                    R.string.candidates_window,
                    R.drawable.ic_baseline_list_alt_24,
                    NavigationRoute.CandidatesWindow,
                )
                addDestinationPreference(
                    R.string.theme,
                    R.drawable.ic_baseline_color_lens_24,
                    NavigationRoute.Theme,
                )
                addDestinationPreference(
                    R.string.clipboard,
                    R.drawable.ic_clipboard_24,
                    NavigationRoute.Clipboard,
                )
                addDestinationPreference(
                    R.string.advanced,
                    R.drawable.ic_baseline_more_horiz_24,
                    NavigationRoute.Advanced,
                )
            }
        }
    }
}
