package com.xvince.zenith.terracotta

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.text.InputType
import android.util.Log
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.loadingindicator.LoadingIndicator
import com.xvince.zenith.R
import com.xvince.zenith.feature.accounts.AccountsManager
import com.xvince.zenith.ui.layout.SegmentedCards
import com.xvince.zenith.utils.ZHTools
import net.burningtnt.terracotta.TerracottaAndroidAPI
import kotlin.concurrent.thread

/** The in-game multiplayer menu */
class TerracottaDialog(private val activity: Activity) {
    private var dialog: AlertDialog? = null
    private var shownState: String? = null
    private lateinit var content: LinearLayout

    fun show() {
        try {
            Terracotta.initialize(activity) { activity.runOnUiThread { requestVpn() } }
        } catch (e: Throwable) {
            Toast.makeText(activity, e.message ?: e.toString(), Toast.LENGTH_LONG).show()
            return
        }

        content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val padding = dimen(R.dimen._16sdp)
            setPadding(padding, 0, padding, 0)
        }
        dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.terracotta_title)
            .setView(ScrollView(activity).apply { addView(content) })
            .setPositiveButton(R.string.generic_close, null)
            .setOnDismissListener { Terracotta.listener = null }
            .show()

        Terracotta.listener = { render(it) }
        shownState = null
        render(Terracotta.state)
    }

    /** Called with the answer to the system's VPN permission prompt */
    fun onVpnResult(granted: Boolean) {
        if (granted) startVpn()
        else {
            runCatching { TerracottaAndroidAPI.getPendingVpnServiceRequest().reject() }
            Terracotta.setWaiting()
        }
    }

    private fun requestVpn() {
        val intent = VpnService.prepare(activity)
        if (intent != null) activity.startActivityForResult(intent, VPN_REQUEST)
        else startVpn()
    }

    private fun startVpn() {
        activity.startForegroundService(Intent(activity, TerracottaVpnService::class.java))
    }

    private var leaving = false

    /**
     * Stopping the native backend can block, so it runs off the UI thread.
     * The tunnel is closed only after it returns, while nothing is using it anymore.
     */
    private fun leave() {
        if (leaving) return
        leaving = true
        thread(name = "TerracottaLeave") {
            val result = runCatching { Terracotta.setWaiting() }
            activity.runOnUiThread {
                leaving = false
                result.onFailure { Log.w("TerracottaDialog", "Failed to leave the room", it) }
                activity.stopService(Intent(activity, TerracottaVpnService::class.java))
            }
        }
    }

    private fun render(state: Terracotta.State) {
        //Only the player list changes within a state, don't reset the typed code for nothing
        val key = "${state.state}${state.room}${state.url}${state.profiles?.joinToString { it.name.orEmpty() }}"
        if (key == shownState) return
        shownState = key
        content.removeAllViews()

        when (state.state) {
            "waiting", "" -> renderWaiting()
            "host-scanning" -> progress(R.string.terracotta_scanning)
            "host-starting" -> progress(R.string.terracotta_starting)
            "guest-connecting", "guest-starting" -> progress(R.string.terracotta_connecting)
            "host-ok" -> ready(R.string.terracotta_hosting, state.room, state.profiles)
            "guest-ok" -> ready(R.string.terracotta_joined, state.url, state.profiles)
            "exception" -> {
                text(activity.getString(R.string.terracotta_error))
                ERRORS.getOrNull(state.errorType)?.let { text(activity.getString(it)) }
                button(R.string.terracotta_stop) { leave() }
            }
        }
    }

    private fun renderWaiting() {
        val player = AccountsManager.currentAccount?.username
        card(0, 2, R.string.terracotta_host, R.string.terracotta_host_desc) { Terracotta.host(player) }

        val input = EditText(activity).apply {
            setBackgroundResource(R.drawable.background_field)
            hint = "U/XXXX-XXXX-XXXX-XXXX"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        card(1, 2, R.string.terracotta_join, R.string.terracotta_join_desc) {
            if (!Terracotta.join(input.text.toString().trim(), player)) {
                toast(R.string.terracotta_invalid_code)
            }
        }
        content.addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dimen(R.dimen._8sdp) })
        button(R.string.terracotta_paste) {
            val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            input.setText(clipboard.primaryClip?.getItemAt(0)?.coerceToText(activity)?.toString()?.trim())
        }

        text(activity.getString(R.string.terracotta_credit), small = true).setOnClickListener {
            ZHTools.openLink(activity, "https://github.com/burningtnt/Terracotta")
        }
    }

    private fun progress(message: Int) {
        content.addView(LoadingIndicator(activity), LinearLayout.LayoutParams(dimen(R.dimen._36sdp), dimen(R.dimen._36sdp)))
        text(activity.getString(message))
        button(R.string.terracotta_stop) { leave() }
    }

    private fun ready(message: Int, value: String?, profiles: List<Terracotta.Profile>?) {
        text(activity.getString(message))
        text(value.orEmpty()).apply {
            textSize = 20f
            setTextIsSelectable(true)
        }
        button(R.string.terracotta_copy) {
            val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Terracotta", value.orEmpty()))
            toast(R.string.terracotta_copied)
        }
        val names = profiles?.mapNotNull { it.name }.orEmpty()
        if (names.isNotEmpty()) text(activity.getString(R.string.terracotta_players, names.joinToString()))
        button(R.string.terracotta_stop) { leave() }
    }

    private fun card(index: Int, count: Int, title: Int, description: Int, action: () -> Unit) {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val padding = dimen(R.dimen._12sdp)
            setPadding(padding, padding, padding, padding)
            setOnClickListener { action() }
        }
        row.addView(label(activity.getString(title)).apply {
            textSize = 16f
            paint.isFakeBoldText = true
        })
        row.addView(label(activity.getString(description)))
        content.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        SegmentedCards.apply(row, index, count)
    }

    private fun label(value: String) = TextView(activity).apply {
        text = value
        setTextColor(ContextCompat.getColor(activity, R.color.black_or_white))
    }

    private fun text(value: String, small: Boolean = false): TextView {
        val view = label(value)
        view.textSize = if (small) 11f else 14f
        view.setPadding(0, dimen(R.dimen._8sdp), 0, 0)
        content.addView(view)
        return view
    }

    private fun button(label: Int, action: () -> Unit) {
        val button = MaterialButton(activity).apply {
            setText(label)
            setOnClickListener { action() }
        }
        content.addView(button as View, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun dimen(id: Int) = activity.resources.getDimensionPixelSize(id)

    private fun toast(message: Int) = Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()

    companion object {
        const val VPN_REQUEST = 7421

        private val ERRORS = listOf(
            R.string.terracotta_error_0,
            R.string.terracotta_error_1,
            R.string.terracotta_error_2,
            R.string.terracotta_error_3,
            R.string.terracotta_error_4,
            R.string.terracotta_error_5
        )
    }
}
