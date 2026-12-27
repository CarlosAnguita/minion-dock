package com.miniondock.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.ArrayAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.miniondock.DockPrefs
import com.miniondock.MinionDockApp
import com.miniondock.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: DockPrefs
    private var launchable: List<Pair<String, String>> = emptyList()

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
            prefs.customImageUri = uri.toString()
            prefs.avatarStyle = DockPrefs.STYLE_CUSTOM
            binding.styleCustom.isChecked = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        prefs = (application as MinionDockApp).prefs

        when (prefs.avatarStyle) {
            DockPrefs.STYLE_CLASSIC -> binding.styleClassic.isChecked = true
            DockPrefs.STYLE_CUSTOM -> binding.styleCustom.isChecked = true
            else -> binding.styleBlob.isChecked = true
        }
        binding.idleTimeout.setText((prefs.idleTimeoutMs / 1000L).toString())
        binding.lanHost.setText(prefs.lanHost)
        binding.useRoot.isChecked = prefs.useRoot
        binding.floatingButton.isChecked = prefs.floatingButton

        launchable = loadLaunchableApps()
        val labels = launchable.map { it.first }
        binding.appSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        val selected = launchable.indexOfFirst { it.second == prefs.grokPackage }.coerceAtLeast(0)
        if (labels.isNotEmpty()) binding.appSpinner.setSelection(selected)

        binding.pickImage.setOnClickListener { picker.launch(arrayOf("image/*")) }
        binding.saveButton.setOnClickListener { save() }
    }

    private fun save() {
        prefs.avatarStyle = when {
            binding.styleClassic.isChecked -> DockPrefs.STYLE_CLASSIC
            binding.styleCustom.isChecked -> DockPrefs.STYLE_CUSTOM
            else -> DockPrefs.STYLE_BLOB
        }
        val seconds = binding.idleTimeout.text.toString().toLongOrNull() ?: 60L
        prefs.idleTimeoutMs = seconds * 1000L
        prefs.lanHost = binding.lanHost.text.toString()
        prefs.useRoot = binding.useRoot.isChecked
        prefs.floatingButton = binding.floatingButton.isChecked
        val index = binding.appSpinner.selectedItemPosition
        if (index in launchable.indices) {
            prefs.grokPackage = launchable[index].second
        }
        (application as MinionDockApp).stateMachine.updateConfig(prefs.idleTimeoutMs, prefs.useRoot)
        finish()
    }

    private fun loadLaunchableApps(): List<Pair<String, String>> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        val apps = resolved.map {
            val label = it.loadLabel(packageManager).toString()
            label to it.activityInfo.packageName
        }.distinctBy { it.second }.sortedBy { it.first.lowercase() }
        val grok = apps.filter { it.second == DockPrefs.DEFAULT_GROK_PACKAGE || it.first.contains("Grok", true) }
        return (grok + apps).distinctBy { it.second }
    }
}
