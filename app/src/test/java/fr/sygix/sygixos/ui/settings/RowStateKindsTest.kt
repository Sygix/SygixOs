/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fr.sygix.sygixos.R
import fr.sygix.sygixos.core.designsystem.RowStateKind
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RowStateKindsTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private val states = R.string::class.java.fields
        .filter { it.name.startsWith("setup_state_") || it.name.startsWith("tsuyu_state_") || it.name in setOf("setup_debug_enabled", "setup_debug_disabled") }
        .map { it.getInt(null) }

    private fun words(kind: RowStateKind) = states.filter { rowStateKind(it) == kind }.map { context.getString(it, 42) }.toSet()

    @Test
    fun `every state has the icon of its kind`() {
        assertEquals(setOf("Fait", "Active", "Actif", "Activé", "Installé"), words(RowStateKind.DONE))
        assertEquals(setOf("En attente…", "En cours…", "Téléchargement… 42 %", "Vérification…", "Installation…"), words(RowStateKind.RUNNING))
        assertEquals(setOf("Échec", "Bloqué", "Bloquée"), words(RowStateKind.PROBLEM))
        assertEquals(
            setOf(
                "À faire", "À venir", "À configurer", "En partie", "Non utilisée", "Inchangé", "Annulée", "Désactivé",
                "Indisponible", "Indisponible sur cette TV", "Arrêté", "Arrêtée", "Non installé", "À installer", "À autoriser", "À mettre à jour",
            ),
            words(RowStateKind.NEUTRAL),
        )
    }
}
