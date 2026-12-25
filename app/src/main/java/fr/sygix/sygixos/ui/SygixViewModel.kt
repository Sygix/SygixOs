/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import fr.sygix.sygixos.AppGraph
import fr.sygix.sygixos.SygixOsApp

inline fun <reified VM : ViewModel> sygixViewModelFactory(noinline create: (AppGraph) -> VM): ViewModelProvider.Factory =
    viewModelFactory { initializer { create((this[APPLICATION_KEY] as SygixOsApp).graph) } }

@Composable
inline fun <reified VM : ViewModel> sygixViewModel(noinline create: (AppGraph) -> VM): VM = viewModel(factory = sygixViewModelFactory(create))
