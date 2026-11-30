// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright (C) 2026 Michele Salerno e i contributori di EduWISP
package org.eduwisp.famiglia

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import org.eduwisp.famiglia.sync.Controllo
import org.eduwisp.famiglia.ui.AppFamiglia
import org.eduwisp.famiglia.ui.Sblocco

/** FragmentActivity: serve allo sblocco con impronta o PIN del telefono (androidx.biometric). */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        Controllo.pianifica(this)
        setContent { AppFamiglia(Sessione(this)) }
    }

    override fun onStart() {
        super.onStart()
        Sblocco.inPrimoPiano()
    }

    override fun onStop() {
        Sblocco.inSottofondo()
        super.onStop()
    }
}
