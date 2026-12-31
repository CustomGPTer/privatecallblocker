// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.ui.numbers

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import uk.jj.blocker.R
import uk.jj.blocker.data.*
import uk.jj.blocker.ui.*
import uk.jj.blocker.ui.components.*
import uk.jj.blocker.ui.theme.P

/** "Two numbers you've blocked start the same." Offers to block the whole run, and never asks again after a no. */
@Composable
fun PatternCard(p: Pattern, modifier: Modifier = Modifier, onDone: () -> Unit = {}) { val view = LocalView.current; val start = remember(p.stem) { Numbers.prettyRange(p.stem) }; val span = remember(p.stem) { Numbers.span(p.stem) }
    GlassCard(modifier, padding = 16.dp, tint = P.peri) {
        Row(verticalAlignment = Alignment.CenterVertically) { IconTile(Icons.Rounded.AutoAwesome, P.peri, 42.dp); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(s(R.string.pat_title), style = MaterialTheme.typography.titleMedium); Text(many(R.plurals.pat_b, p.found, count(p.found.toLong()), start.replace(' ', '\u00A0')), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp)) } }
        Spacer(Modifier.height(14.dp)); ButtonPair { SecondaryButton(s(R.string.pat_yes, count(span)), icon = Icons.Rounded.Block, tint = P.danger) { Repo.block(p.entry); view.thud(); onDone() }; SecondaryButton(s(R.string.pat_no)) { Repo.pass(p); view.tick(); onDone() } }
    } }
